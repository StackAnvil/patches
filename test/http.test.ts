import { expect, test } from "bun:test";
import { FetchHttpClient, HttpClientRequest } from "effect/http";
import { downloadVerified, sendRequest } from "../src/http.ts";

test("the shared HTTP client reads each request and response independently", async () => {
  const read = (text: string) =>
    sendRequest(
      HttpClientRequest.get(`data:text/plain,${text}`),
      (response) => response.text,
      FetchHttpClient.layer,
    );
  const responses = await Promise.all([read("one"), read("two")]);
  expect(responses.map((response) => response.body)).toEqual(["one", "two"]);
});

test("a changed upstream archive fails checksum verification before extraction", async () => {
  const sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
  expect(await downloadVerified("data:application/octet-stream,abc", sha256)).toEqual(Buffer.from("abc"));
  await expect(downloadVerified("data:application/octet-stream,abd", sha256)).rejects.toThrow(/Checksum mismatch/);
});
