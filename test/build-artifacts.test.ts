import { mkdtemp, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { expect, test } from "bun:test";
import { collectCubeModules, readBuildArtifact } from "../src/build.ts";
import { listArtifacts } from "../src/model.ts";

test("selects the main ViaProxy JAR from the build output", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-artifacts-"));
  try {
    const libs = join(directory, "build", "libs");
    await mkdir(libs, { recursive: true });
    for (const name of ["ViaProxy-3.4.14-StackAnvil.jar", "ViaProxy-3.4.14-StackAnvil+java8.jar", "ViaProxy-3.4.14-StackAnvil-sources.jar"]) {
      await writeFile(join(libs, name), "");
    }
    expect(await listArtifacts(directory)).toEqual([join(libs, "ViaProxy-3.4.14-StackAnvil.jar")]);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("a selected Gradle module supplies both the distributed JAR and its matching publication", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-build-artifacts-"));
  const write = async (path: string, content: string) => {
    await mkdir(join(directory, path, ".."), { recursive: true });
    await writeFile(join(directory, path), content);
  };
  try {
    const pom = (artifact: string) =>
      `<project><groupId>org.oryxel.cube</groupId><artifactId>${artifact}</artifactId><version>1.3</version></project>`;
    await write("build/libs/cubeconverter-1.3.jar", "standard");
    await write("build/publications/maven/pom-default.xml", pom("cubeconverter"));
    await write("vv-json/build/libs/vv-json-1.3.jar", "ViaVersion");
    await write("vv-json/build/libs/vv-json-1.3-sources.jar", "sources");
    await write("vv-json/build/publications/other/pom-default.xml", pom("wrong-publication"));
    await write("vv-json/build/publications/maven/pom-default.xml", pom("vv-json"));
    const selected = await readBuildArtifact(directory, {
      publication: "Maven",
      artifactProject: ":vv-json",
    });
    expect(selected.artifact).toBe(join(directory, "vv-json/build/libs/vv-json-1.3.jar"));
    expect(selected.pom).toBe(pom("vv-json"));
    expect(selected.coordinate).toEqual({
      group: "org.oryxel.cube",
      artifact: "vv-json",
      version: "1.3",
    });
    expect((await readBuildArtifact(directory, { publication: "Maven" })).coordinate.artifact).toBe(
      "cubeconverter",
    );
    await rm(join(directory, "vv-json/build/publications/maven"), { recursive: true });
    await expect(
      readBuildArtifact(directory, { publication: "Maven", artifactProject: ":vv-json" }),
    ).rejects.toThrow();
    await expect(
      readBuildArtifact(directory, { publication: "Maven", artifactProject: "../elsewhere" }),
    ).rejects.toThrow(/Invalid Gradle artifact project/);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("CubeConverter publishes the libraries from the current Gradle project and version", async () => {
  const directory = await mkdtemp(join(tmpdir(), "stackanvil-cube-"));
  const repo = join(directory, "repo");
  const dist = join(directory, "dist");
  const version = "2.9.6-StackAnvil.0.10.11";
  const build = () => collectCubeModules(directory, repo, dist, version);
  const library = join(repo, "org", "oryxel", "cube", "molang", version);
  const name = `molang-${version}`;
  const pom = join(library, `${name}.pom`);
  try {
    await mkdir(library, { recursive: true });
    await writeFile(join(library, `${name}.jar`), "library");
    expect(await build()).toEqual([]);
    await mkdir(join(directory, "molang"));
    await writeFile(join(directory, "molang", "build.gradle"), "");
    await expect(build()).rejects.toThrow();
    const xml = (id: string) => `<project><groupId>org.oryxel.cube</groupId><artifactId>${id}</artifactId><version>${version}</version></project>`;
    await writeFile(pom, xml("molang-modern"));
    await expect(build()).rejects.toThrow(/Mismatched/);
    await writeFile(pom, xml("molang"));
    expect(await build()).toEqual([{
      name: "molang",
      file: `${name}.jar`,
      sha256: Bun.SHA256.hash("library", "hex"),
      pomSha256: Bun.SHA256.hash(xml("molang"), "hex"),
    }]);
    expect(await readFile(join(dist, "maven", `${name}.jar`), "utf8")).toBe("library");
    expect(await readFile(join(dist, "maven", `${name}.pom`), "utf8")).toBe(xml("molang"));
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
