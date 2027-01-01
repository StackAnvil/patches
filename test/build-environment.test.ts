import { afterEach, expect, test } from "bun:test";
import { copyFile, mkdtemp, mkdir, rm, writeFile } from "node:fs/promises";
import { delimiter, join } from "node:path";
import { tmpdir } from "node:os";
import {
  buildEnvironment,
  builtinAssetArguments,
  gradleCommand,
  prepareBuildInputs,
} from "../src/build.ts";
import { buildOrder, buildTargets } from "../src/dependencies.ts";
import { getTargets, root } from "../src/model.ts";

const variables = [
  "STACKANVIL_JAVA_17",
  "STACKANVIL_JAVA_25",
  "STACKANVIL_JAVA_99",
  "STACKANVIL_OREUI_SHAPER_RESOURCES",
  "STACKANVIL_REQUIRE_ALL_OREUI_SHAPERS",
  "JAVA_HOME",
  "HOME",
] as const;
const saved = Object.fromEntries(variables.map((name) => [name, process.env[name]]));
const directories: string[] = [];

const javaExecutable = process.platform === "win32" ? "java.exe" : "java";

async function jdk(javaVersion: string): Promise<string> {
  const home = await mkdtemp(join(tmpdir(), "stackanvil-jdk-"));
  directories.push(home);
  await mkdir(join(home, "bin"));
  await writeFile(join(home, "bin", javaExecutable), "");
  await writeFile(join(home, "release"), `IMPLEMENTOR="Test"\nJAVA_VERSION="${javaVersion}"\n`);
  return home;
}

afterEach(async () => {
  for (const name of variables) {
    const value = saved[name];
    if (value === undefined) delete process.env[name];
    else process.env[name] = value;
  }
  await Promise.all(
    directories.splice(0).map((path) => rm(path, { recursive: true, force: true })),
  );
});

test("the target JDK replaces the host runtime without changing the host environment", async () => {
  const home = await jdk("17.0.15");
  const hostHome = process.env["JAVA_HOME"];
  const hostPath = process.env["PATH"];
  process.env["STACKANVIL_JAVA_17"] = home;
  const environment = await buildEnvironment("17");
  expect(environment["JAVA_HOME"]).toBe(home);
  // Windows keeps the host's `Path` spelling, and the child must see exactly one search path.
  const pathKeys = Object.keys(environment).filter((key) => key.toUpperCase() === "PATH");
  expect(pathKeys).toHaveLength(1);
  expect(environment[pathKeys[0] ?? "PATH"]?.split(delimiter)[0]).toBe(join(home, "bin"));
  expect(process.env["JAVA_HOME"]).toBe(hostHome);
  expect(process.env["PATH"]).toBe(hostPath);
});

test("Windows launches the wrapper JAR with the checkout and user JVM options and literal arguments", async () => {
  const home = await jdk("17.0.15");
  const project = await mkdtemp(join(tmpdir(), "stackanvil-gradle-"));
  directories.push(project);
  await mkdir(join(project, "gradle", "wrapper"), { recursive: true });
  const wrapper = join(project, "gradle", "wrapper", "gradle-wrapper.jar");
  await writeFile(wrapper, "");
  await writeFile(
    join(project, "gradlew.bat"),
    '@rem Add default JVM options here.\r\nset DEFAULT_JVM_OPTS="-Xmx128m" "-Xms64m"\r\n',
  );
  // cmd.exe would expand %USERNAME% before Gradle saw the path.
  const literal = "C:\\Users\\%USERNAME%\\gradle";
  expect(
    gradleCommand(
      ["--no-daemon", `-PstackanvilMavenRepo=${literal}`, literal],
      project,
      {
        JAVA_HOME: home,
        JAVA_OPTS: '-Dfile.encoding=UTF-8 "-Djava.io.tmpdir=C:\\Build Temp" -Dlabel=ab\\"cd',
        GRADLE_OPTS: "-Dorg.gradle.debug=false",
      },
      "win32",
    ),
  ).toEqual({
    program: join(home, "bin", "java.exe"),
    args: [
      "-Xmx128m",
      "-Xms64m",
      "-Dfile.encoding=UTF-8",
      "-Djava.io.tmpdir=C:\\Build Temp",
      '-Dlabel=ab"cd',
      "-Dorg.gradle.debug=false",
      "-Dorg.gradle.appname=gradlew",
      "-classpath",
      wrapper,
      "org.gradle.wrapper.GradleWrapperMain",
      "--no-daemon",
      `-PstackanvilMavenRepo=${literal}`,
      literal,
    ],
  });
});

test("an override that is not the requested Java version stops the build", async () => {
  const home = await jdk("21.0.11");
  process.env["STACKANVIL_JAVA_17"] = home;
  await expect(buildEnvironment("17")).rejects.toThrow(
    `STACKANVIL_JAVA_17 must name a Java 17 JDK home, but ${home} is Java 21.`,
  );
  process.env["STACKANVIL_JAVA_17"] = join(home, "missing");
  await expect(buildEnvironment("17")).rejects.toThrow(
    `is not a JDK home with bin/${javaExecutable} and a release file`,
  );
});

test("the host JAVA_HOME is used only when it has the requested version", async () => {
  process.env["HOME"] = await mkdtemp(join(tmpdir(), "stackanvil-home-"));
  directories.push(process.env["HOME"]);
  process.env["JAVA_HOME"] = await jdk("21.0.11");
  await expect(buildEnvironment("99")).rejects.toThrow("Java 99 is missing");
  process.env["JAVA_HOME"] = await jdk("99.0.1");
  expect((await buildEnvironment("99"))["JAVA_HOME"]).toBe(process.env["JAVA_HOME"]);
});

test("a full build reports every missing input before the first Gradle build", async () => {
  const repository = await mkdtemp(join(tmpdir(), "stackanvil-build-inputs-"));
  directories.push(repository);
  await writeFile(join(repository, "bedrock-assets.json"), '{"version":"1.26.60.5"}');
  process.env["STACKANVIL_OREUI_SHAPER_RESOURCES"] = join(repository, "shaper");
  // Release mode reports missing engines instead of compiling the host's.
  process.env["STACKANVIL_REQUIRE_ALL_OREUI_SHAPERS"] = "1";
  process.env["STACKANVIL_JAVA_17"] = await jdk("21.0.11");
  process.env["STACKANVIL_JAVA_25"] = await jdk("25.0.1");
  const targets = buildTargets(await getTargets());
  await copyFile(join(root,"cubeconverter.json"),join(repository,"cubeconverter.json"));
  const result = prepareBuildInputs(buildOrder(targets, "all"), targets, repository);
  // CubeConverter and ViaBedrock come first in the order, but the add-on's inputs are still checked.
  await expect(result).rejects.toThrow("STACKANVIL_JAVA_17 must name a Java 17 JDK home");
  await expect(result).rejects.toThrow("Bundled Bedrock UI is missing for 1.26.60.5");
  await expect(result).rejects.toThrow("OreUI shaper resources are missing for linux-x64");
});

test("add-on PR builds use the tracked assets without the setup-only OreUI shaper", async () => {
  process.env["STACKANVIL_OREUI_SHAPER_RESOURCES"] = join(tmpdir(), "stackanvil-missing-shaper");
  expect(await builtinAssetArguments("viafabricplus-bedrock")).toEqual([
    expect.stringMatching(/^-PbedrockBuiltinAssets=/u),
  ]);
});
