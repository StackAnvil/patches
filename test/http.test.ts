import { expect, test } from "bun:test";
import { FetchHttpClient, HttpClientRequest } from "effect/http";
import { sendRequest } from "../src/http.ts";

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
