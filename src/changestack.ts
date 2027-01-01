import { writeFileSync } from "node:fs";
import { mkdtemp, rm } from "node:fs/promises";
import { basename, join } from "node:path";
import { Effect, Schema, Record } from "effect";
import { isOneOf, parseJson, required } from "./guards.ts";
import { print } from "./output.ts";
import { patchGroups, root } from "./model.ts";
import { gitCommand, scratchEnvironment } from "./process.ts";

const projects = {
  viabedrock: "ViaVersionAddons/ViaBedrock",
  "viafabricplus-bedrock": "ViaVersionAddons/viafabricplus-bedrock",
  cubeconverter: "AlexProgrammerDE/CubeConverter",
  viaproxy: "ViaVersion/ViaProxy",
  viafabricplus: "ViaVersion/ViaFabricPlus",
};
type Project = keyof typeof projects;
const noticePath = ".github/changestack-notice.md";
const targets = Schema.Record(
  Schema.String,
  Schema.Struct({ baseSha: Schema.String, upstream: Schema.optionalKey(Schema.String) }),
);
const series = Schema.Record(
  Schema.String,
  Schema.Array(Schema.Union([Schema.String, Schema.Struct({ file: Schema.String })])),
);
const legacy = ["branding", "features", "custom"];
const modes = ["backfill", "sync", "verify"] as const;

function patchIds(list: string, manifest: string) {
  const blobs = new Map(
    list.split("\n").map((line) => {
      const [hash, path] = line.split("\t");
      return [path, required(hash, "blob")];
    }),
  );
  const data = parseJson(series, manifest);
  const groups: readonly string[] = data["branding"] ? legacy : patchGroups;
  if (
    Record.keys(data).some((group) => !groups.includes(group)) ||
    groups.slice(0, 3).some((group) => !data[group])
  )
    throw new Error("Unsupported patch series");
  return groups.flatMap((group) =>
    (data[group] ?? []).map((entry) => {
      const path = `${group}/${typeof entry === "string" ? entry : entry.file}`;
      return required(blobs.get(path), path);
    }),
  );
}

// Read new blobs together. Keep the original bytes, including binary patches and line endings.
function materialize(source: string, cache: string, ids: string[], seen: Set<string>) {
  const missing = ids.filter((id) => !seen.has(id));
  if (missing.length > 0) {
    const result = Bun.spawnSync(["git", "cat-file", "--batch"], {
      cwd: source,
      env: scratchEnvironment(),
      stdin: Buffer.from(`${missing.join("\n")}\n`),
    });
    if (!result.success) throw new Error(result.stderr.toString());
    let offset = 0;
    for (const id of missing) {
      const end = result.stdout.indexOf(10, offset);
      const [hash, type, size] = result.stdout.toString("utf8", offset, end).split(" ");
      const next = end + 1 + Number(size);
      if (hash !== id || type !== "blob" || result.stdout[next] !== 10)
        throw new Error(`Invalid patch blob ${id}`);
      writeFileSync(join(cache, id), result.stdout.subarray(end + 1, next));
      seen.add(id);
      offset = next + 1;
    }
  }
  return ids.map((id) => join(basename(cache), id));
}

export const replay = Effect.fn("replay")(function* (
  project: Project,
  mode: (typeof modes)[number],
  source: string,
) {
  const dir = join(source, ".stackanvil", "changestack", `${project}.git`);

  const env = scratchEnvironment();
  const read = (...args: string[]) => gitCommand(args, source, env);
  yield* read("init", "--bare", "-q", dir);
  const cache = yield* Effect.acquireRelease(
    Effect.promise(() => mkdtemp(join(dir, "replay-"))),
    (path) => Effect.promise(() => rm(path, { recursive: true, force: true })),
  );
  const indexEnv = { ...env, GIT_INDEX_FILE: join(cache, "index") };
  const git = (...args: string[]) => gitCommand(args, dir, indexEnv);
  yield* git("symbolic-ref", "HEAD", "refs/heads/main");

  const ref = "refs/heads/main";
  const current = yield* git("for-each-ref", "--format=%(objectname)", ref);
  const prefix = `patches/${project}`;
  const changes = (range: string) =>
    read(
      "log",
      "--first-parent",
      "--reverse",
      "--format=%H",
      range,
      "--",
      "targets.json",
      noticePath,
      prefix,
    ).pipe(Effect.map((log) => log.split("\n").filter(Boolean)));

  // A push can merge the previous main as a second parent. Follow the published
  // lineage up to that point, then replay the merge itself, even when its tree
  // matches its first parent and a path-limited git log would omit it.
  const published = current
    ? (yield* git(
        "log",
        "--first-parent",
        "--format=%(trailers:key=StackAnvil-Commit,valueonly,separator=%x2C)",
        current,
      ))
        .split("\n")
        .filter(Boolean)
    : [];
  // A fresh clone has no mirror trailers for the two camera updates already
  // published before the library branch became main.
  if (project === "viabedrock" || project === "viafabricplus-bedrock") {
    const camera =
      project === "viabedrock"
        ? "f35d29aaef8380264b700ba82ef6ae8cd9b000a4"
        : "e75a9af8d9a8b16c737cd27248de45a2507977cc";
    const latest = published[0];
    if (
      !published.includes(camera) &&
      (yield* read("merge-base", "--is-ancestor", camera, "HEAD").pipe(Effect.isSuccess)) &&
      (!latest ||
        (yield* read("merge-base", "--is-ancestor", latest, camera).pipe(Effect.isSuccess)))
    )
      published.unshift(camera);
  }
  let end = "HEAD";
  let lineage = new Set((yield* read("rev-list", "--first-parent", end)).split("\n"));
  const suffix: string[] = [];
  for (const sha of published) {
    if (lineage.has(sha)) continue;
    if (
      !/^[a-f0-9]{40}$/u.test(sha) ||
      !(yield* read("merge-base", "--is-ancestor", sha, end).pipe(Effect.isSuccess))
    )
      return yield* Effect.fail(`Cannot resume from ${current}: unrelated source ${sha}`);
    // Unrelated changes can put the second parent ahead of the published
    // source. Walk all parents to reach it, then select the first merge on main.
    const descendants = yield* read(
      "rev-list",
      "--ancestry-path",
      "--topo-order",
      "--reverse",
      `${sha}..${end}`,
    );
    const merge = descendants.split("\n").find(lineage.has.bind(lineage));
    if (!merge) return yield* Effect.fail(`Cannot find the merge of ${sha} into ${end}`);
    suffix.unshift(merge, ...(yield* changes(`${merge}..${end}`)));
    end = sha;
    lineage = new Set((yield* read("rev-list", "--first-parent", end)).split("\n"));
  }
  const history = [...(yield* changes(end)), ...suffix];
  if (mode !== "backfill" && !current)
    return yield* Effect.fail(`Run backfill first for ${project}`);
  let tip = mode === "verify" ? "" : current;
  let base = "";
  let tree = "";
  let start = 0;
  if (current && mode !== "verify") {
    const message = yield* git("show", "-s", "--format=%B", current);
    const match = /StackAnvil-Commit: ([a-f0-9]{40})\nStackAnvil-Upstream: ([a-f0-9]{40})$/u.exec(
      message,
    );
    start = history.indexOf(match?.[1] ?? "") + 1;
    if (!start) return yield* Effect.fail(`Cannot resume from ${current}`);
    base = required(match?.[2], "upstream");
    tree = yield* git("rev-parse", `${current}^{tree}`);
  }
  const seen = new Set<string>();
  let count = 0;
  for (const sha of history.slice(start)) {
    // Version the notice with the stack so earlier published commits keep their IDs.
    const notice = yield* read("ls-tree", "--format=%(objectname)", sha, noticePath);
    // ViaFabricPlus left the stack in 4030240b. Use its last snapshot for notice updates.
    const snapshot =
      notice && project === "viafabricplus" ? "e79f1c9d96f4d6cbb49e03743c9a11560963b95d" : sha;
    const metadata = yield* read("show", `${snapshot}:targets.json`);
    const target = parseJson(targets, metadata)[project];
    if (!target) continue;
    const pin = target.baseSha;
    if (!/^[a-f0-9]{40}$/u.test(pin)) return yield* Effect.fail(`Invalid pin ${pin}`);
    const path = `${snapshot}:${prefix}`;
    const list = yield* read("ls-tree", "-r", "--format=%(objectname)%x09%(path)", path);
    const manifest = yield* read("show", `${path}/series.json`);
    const ids = patchIds(list, manifest);
    // The following commit 7d40b30b rebased only patch 0049 onto the HTTPS change.
    if (sha === "c368b973e6bc1fc7801f698f3515c2ba468570a9" && project === "viafabricplus-bedrock") {
      const index = ids.indexOf("965c99b8c55678910037d4b555e8c2466ad5735d");
      if (index === -1) return yield* Effect.fail("Missing historical server status patch");
      ids[index] = "9408459cb71406daf51730fc38df0ffc975be292";
    }
    const files = materialize(source, cache, ids, seen);
    if (base !== pin && !(yield* git("cat-file", "-e", `${pin}^{commit}`).pipe(Effect.isSuccess))) {
      yield* git(
        "fetch",
        "-q",
        "--no-tags",
        `https://github.com/${target.upstream ?? projects[project]}.git`,
        pin,
      );
    }
    const apply = (flags: string[]) =>
      Effect.gen(function* () {
        yield* git("read-tree", pin);
        if (files.length > 0)
          yield* git("apply", "--cached", "--quiet", "--whitespace=nowarn", ...flags, ...files);
      });
    // b702f8c6 confirms the inventory patch's build.gradle (4dc057a0) resolves
    // the overlapping test dependencies in the preceding resource pack change.
    const gradleConflict =
      project === "viabedrock" && sha === "5a089b4897838bf12c6cf2acfcbc699a702a7cc8";
    yield* apply([]).pipe(
      Effect.catch(() => apply(gradleConflict ? ["--3way", "--theirs"] : ["--3way"])),
      Effect.mapError((error) => `${project} at ${sha}: ${error.message}`),
    );

    if (notice) {
      const header = yield* read("cat-file", "blob", notice);
      const original = yield* gitCommand(["show", ":README.md"], dir, indexEnv, false);
      const file = join(cache, "README.md");
      writeFileSync(file, `${header}\n\n${original}`);
      const blob = yield* git("hash-object", "-w", file);
      yield* git("update-index", "--cacheinfo", `100644,${blob},README.md`);
    }
    const next = yield* git("write-tree");
    if (next === tree && pin === base) continue;
    const [name, email, date, committer, mail, time, body] = (yield* read(
      "show",
      "-s",
      "--format=%an%x00%ae%x00%aI%x00%cn%x00%ce%x00%cI%x00%B",
      sha,
    )).split("\0");
    const parents = ["-p", tip || pin];
    if (tip && base !== pin && tip !== pin) parents.push("-p", pin);
    const message = `${body}\n\nStackAnvil-Commit: ${sha}\nStackAnvil-Upstream: ${pin}`;
    const commit = yield* gitCommand(["commit-tree", next, ...parents, "-m", message], dir, {
      ...env,
      GIT_AUTHOR_NAME: name,
      GIT_AUTHOR_EMAIL: email,
      GIT_AUTHOR_DATE: date,
      GIT_COMMITTER_NAME: committer,
      GIT_COMMITTER_EMAIL: mail,
      GIT_COMMITTER_DATE: time,
    });
    if (mode !== "verify") yield* git("update-ref", ref, commit, tip);
    tip = commit;
    tree = next;
    base = pin;
    count++;
    if (count % 50 === 0) print(project, count, sha);
  }
  if (!tip || tip !== (yield* git("rev-parse", ref)))
    return yield* Effect.fail(`${project} history mismatch`);
  print(project, mode, count, tip, tree);
  return undefined;
}, Effect.scoped);

const main = Effect.gen(function* () {
  const [mode, project] = Bun.argv.slice(2);
  if (
    !mode ||
    !isOneOf(modes, mode) ||
    !project ||
    !(project === "all" || isOneOf(Record.keys(projects), project))
  )
    return yield* Effect.fail("Usage: bun run changestack <backfill|sync|verify> <project|all>");
  if ((yield* gitCommand(["rev-parse", "--is-shallow-repository"], root)) === "true")
    return yield* Effect.fail("Fetch full history first");
  for (const name of Record.keys(projects)) {
    if (project === "all" || project === name) yield* replay(name, mode, root);
  }
  return undefined;
});
if (import.meta.main) await Effect.runPromise(main);
