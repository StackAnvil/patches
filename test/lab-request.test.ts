import { expect, test } from "bun:test";
import { Effect } from "effect";
import { labRequestBytes } from "../src/lab/effect-runtime.ts";
import { stubHttpClient } from "./helpers/http.ts";

function request(response: Response, maximumBytes?: number) {
  return labRequestBytes("https://example.test/file", maximumBytes).pipe(
    Effect.provide(stubHttpClient(() => response)),
    Effect.flip,
    Effect.runPromise,
  );
}

test("lab downloads return the whole body within the size limit", async () => {
  const bytes = await labRequestBytes("https://example.test/file", 4).pipe(
    Effect.provide(stubHttpClient(() => new Response(new Uint8Array([1, 2, 3, 4])))),
    Effect.runPromise,
  );
  expect([...bytes]).toEqual([1, 2, 3, 4]);
});

test("lab downloads report the HTTP status of a failed response", async () => {
  const error = await request(new Response("missing", { status: 404 }));
  expect(error.message).toBe("Download failed: 404 https://example.test/file");
});

test("lab downloads stop once the body exceeds the size limit", async () => {
  const error = await request(new Response(new Uint8Array(5)), 4);
  expect(error.message).toBe("Download exceeds the size limit.");
});
