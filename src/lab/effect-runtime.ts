import type { ExecFileOptionsWithStringEncoding } from "node:child_process";
import { Effect, Schema, Stream } from "effect";
import { FetchHttpClient, HttpClient } from "effect/http";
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
export async function runLabCommand<A, E>(program: Effect.Effect<A, E, HttpClient.HttpClient>) {
  const controller = new AbortController();
  const interrupt = () => {
    controller.abort();
  };
  process.once("SIGINT", interrupt);
  process.once("SIGTERM", interrupt);
  try {
    return await Effect.runPromise(Effect.provide(program, FetchHttpClient.layer), {
      signal: controller.signal,
    });
  } finally {
    process.off("SIGINT", interrupt);
    process.off("SIGTERM", interrupt);
  }
}

/** One deadline owns headers, body consumption, abort, and late-response disposal. */
export function labRequestBytes(url: string, maximumBytes = 512 * 1024 * 1024) {
  return Effect.scoped(
    Effect.gen(function* () {
      // Closing the scope aborts the request, which also cancels an unread body.
      const http = yield* HttpClient.HttpClient;
      const client = HttpClient.withScope(http);
      const response = yield* client
        .get(url)
        .pipe(Effect.mapError((cause) => labError("request headers", cause)));
      if (response.status < 200 || response.status >= 300)
        return yield* LabError.make({
          operation: "download",
          message: `Download failed: ${response.status} ${url}`,
        });
      const chunks = yield* response.stream.pipe(
        Stream.mapError((cause) => labError("read response", cause)),
        Stream.runFoldEffect(
          () => ({ chunks: [] as Uint8Array[], size: 0 }),
          (read, chunk) => {
            read.size += chunk.byteLength;
            if (read.size > maximumBytes)
              return Effect.fail(
                LabError.make({
                  operation: "download",
                  message: "Download exceeds the size limit.",
                }),
              );
            read.chunks.push(chunk);
            return Effect.succeed(read);
          },
        ),
      );
      const bytes = new Uint8Array(chunks.size);
      let offset = 0;
      for (const chunk of chunks.chunks) {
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
