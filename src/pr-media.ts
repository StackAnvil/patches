import { readFile } from "node:fs/promises";
import { extname, resolve } from "node:path";
import { Effect } from "effect";
import { root } from "./model.ts";
import { gh } from "./process.ts";

const asset =
  /^https:\/\/github\.com\/user-attachments\/assets\/([\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12})$/iu;

function imageUrl(cell: string) {
  return /^!\[[^\]\n]+\]\(([^)]+)\)$/u.exec(cell.trim())?.[1];
}

export function hasComparison(markdown: string): boolean {
  const text = markdown
    .replaceAll("\r\n", "\n")
    .replaceAll(/<!--[\s\S]*?(?:-->|$)/gu, "")
    .replaceAll(/^ {0,3}(`{3,}|~{3,})[^\n]*\n[\s\S]*?(?:^ {0,3}\1 *$|(?![\s\S]))/gmu, "");
  const images = /^\| Before \| After \|\n\| --- \| --- \|\n\|([^|\n]+)\|([^|\n]+)\|$/mu.exec(text);
  const videos = /^### Before\n\n(\S+)\n\n### After\n\n(\S+)$/mu.exec(text);
  const before = images ? imageUrl(images[1] ?? "") : videos?.[1];
  const after = images ? imageUrl(images[2] ?? "") : videos?.[2];
  return (
    !!before &&
    !!after &&
    asset.test(before) &&
    asset.test(after) &&
    before.toLowerCase() !== after.toLowerCase()
  );
}

export function comparisonMarkdown(before: string, after: string, video: boolean): string {
  const block = video
    ? `### Before\n\n${before}\n\n### After\n\n${after}`
    : `| Before | After |\n| --- | --- |\n| ![Before](${before}) | ![After](${after}) |`;
  if (!hasComparison(block)) throw new Error("Expected two distinct GitHub attachment URLs");
  return block;
}

async function capture(file: string) {
  const path = resolve(file);
  const bytes = await readFile(path);
  const extension = extname(path).toLowerCase();
  if (extension === ".png" && bytes.subarray(0, 8).equals(Buffer.from("89504e470d0a1a0a", "hex")))
    return { path, bytes, extension, type: "image/png" };
  if ((extension === ".jpg" || extension === ".jpeg") && bytes[0] === 0xff && bytes[1] === 0xd8)
    return { path, bytes, extension, type: "image/jpeg" };
  if (extension === ".mp4" && bytes.toString("ascii", 4, 8) === "ftyp")
    return { path, bytes, extension, type: "video/mp4" };
  throw new Error("Use PNG or JPEG screenshots or MP4 clips");
}

// Fork authors cannot attach files directly to an upstream repository without write access.
export async function uploadComparison(before?: string, after?: string) {
  if (!before || !after)
    throw new Error("Specify --before and --after with reviewed public captures");
  const first = await capture(before);
  const second = await capture(after);
  if (first.bytes.equals(second.bytes)) throw new Error("Before and after captures must differ");
  const video = first.type === "video/mp4";
  if (video !== (second.type === "video/mp4")) throw new Error("Use two screenshots or two videos");
  const repository = await Effect.runPromise(
    gh(["api", "repos/StackAnvil/patches", "--jq", ".id"], root),
  );
  async function upload(file: typeof first, name: string) {
    const query = new URLSearchParams({
      name: name + file.extension,
      content_type: file.type,
      repository_id: repository,
    });
    return Effect.runPromise(
      gh(
        [
          "api",
          "-X",
          "POST",
          `https://uploads.github.com/user-attachments/assets?${query}`,
          "-H",
          "Content-Type: application/octet-stream",
          "--input",
          file.path,
          "--jq",
          ".url",
        ],
        root,
      ),
    );
  }
  return comparisonMarkdown(await upload(first, "before"), await upload(second, "after"), video);
}
