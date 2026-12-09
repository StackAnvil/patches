import { Effect, Layer } from "effect";
import { HttpClient, HttpClientResponse } from "effect/http";

/** An HttpClient layer that answers every request from `respond` without network access. */
export function stubHttpClient(respond: (url: URL) => Response) {
  return Layer.succeed(
    HttpClient.HttpClient,
    HttpClient.make((request, url) =>
      Effect.succeed(HttpClientResponse.fromWeb(request, respond(url))),
    ),
  );
}
