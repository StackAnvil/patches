import type { ExecFileOptionsWithStringEncoding } from "node:child_process";
import { Effect, Schema } from "effect";
import { parseJson } from "../guards.ts";
import { execFileAsync as executeFile } from "../process.ts";

// oxlint-disable-next-line unicorn/throw-new-error -- Schema.TaggedError is a class factory.
export class LabError extends Schema.TaggedError<LabError, { readonly brand: unique symbol }>()(
  "LabError",
  {
    operation: Schema.String,
    message: Schema.String,
    cause: Schema.optionalKey(Schema.Unknown),
  },
) {}

export function labError(operation: string, cause: unknown) {
  return Schema.is(LabError)(cause)
    ? cause
    : LabError.make({
        operation,
        message: cause instanceof Error ? cause.message : String(cause),
        cause,
      });
}

/** Promise adapters belong at filesystem and existing SDK boundaries. */
export function labIO<A>(operation: string, work: (signal: AbortSignal) => PromiseLike<A>) {
  return Effect.tryPromise({
    try: (signal) => Promise.resolve(work(signal)),
    catch: (cause) => labError(operation, cause),
  });
}

export function labValue<A>(operation: string, work: () => A) {
  return Effect.try({ try: work, catch: (cause) => labError(operation, cause) });
}

/** SIGINT/SIGTERM interrupt the root fiber and wait for scoped cleanup. */
export async function runLabCommand<A, E>(program: Effect.Effect<A, E>) {
  const controller = new AbortController();
  const interrupt = () => {
    controller.abort();
  };
  process.once("SIGINT", interrupt);
  process.once("SIGTERM", interrupt);
  try {
    return await Effect.runPromise(program, { signal: controller.signal });
  } finally {
    process.off("SIGINT", interrupt);
    process.off("SIGTERM", interrupt);
  }
}

/** One deadline owns headers, body consumption, abort, and late-response disposal. */
export function labRequestBytes(url: string, maximumBytes = 512 * 1024 * 1024) {
  return Effect.scoped(
    Effect.gen(function* () {
      const owner = yield* Effect.acquireRelease(
        Effect.sync(() => ({
          controller: new AbortController(),
          reader: undefined as ReadableStreamDefaultReader<Uint8Array> | undefined,
          response: undefined as Response | undefined,
        })),
        (held) =>
          Effect.promise(async () => {
            held.controller.abort();
            if (held.reader) {
              await held.reader.cancel().catch(() => {});
              held.reader.releaseLock();
            } else await held.response?.body?.cancel().catch(() => {});
          }),
      );
      const response = yield* labIO("request headers", async () => {
        const fetched = await fetch(url, { signal: owner.controller.signal });
        if (owner.controller.signal.aborted) {
          await fetched.body?.cancel().catch(() => {});
          owner.controller.signal.throwIfAborted();
        }
        owner.response = fetched;
        return fetched;
      });
      if (!response.ok)
        return yield* LabError.make({
          operation: "download",
          message: `Download failed: ${response.status} ${url}`,
        });
      owner.reader = response.body?.getReader();
      const chunks: Uint8Array[] = [];
      let size = 0;
      if (owner.reader) {
        const reader = owner.reader;
        while (true) {
          const chunk = yield* labIO("read response", () => reader.read());
          if (chunk.done) break;
          size += chunk.value.byteLength;
          if (size > maximumBytes)
            return yield* LabError.make({
              operation: "download",
              message: "Download exceeds the size limit.",
            });
          chunks.push(chunk.value);
        }
      }
      const bytes = new Uint8Array(size);
      let offset = 0;
      for (const chunk of chunks) {
        bytes.set(chunk, offset);
        offset += chunk.byteLength;
      }
      return bytes;
    }),
  ).pipe(
    Effect.timeoutOrElse({
      duration: 120_000,
      orElse: () =>
        Effect.fail(LabError.make({ operation: "download", message: "Download timed out." })),
    }),
  );
}

export function labRequestJson<S extends Schema.Decoder<unknown>>(url: string, schema: S) {
  return labRequestBytes(url, 2 * 1024 * 1024).pipe(
    Effect.flatMap((bytes) =>
      labValue("decode response", () => parseJson(schema, new TextDecoder().decode(bytes))),
    ),
  );
}

export function labExecute(
  program: string,
  args: string[],
  options: Omit<ExecFileOptionsWithStringEncoding, "encoding" | "signal"> = {},
) {
  return labIO("execute command", (signal) =>
    executeFile(program, args, { ...options, encoding: "utf8", signal }),
  );
}
