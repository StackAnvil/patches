import { createHash } from "node:crypto";
import { Effect, type Layer, ManagedRuntime } from "effect";
import {
  FetchHttpClient,
  HttpClient,
  type HttpClientError,
  HttpClientRequest,
  type HttpClientResponse,
} from "effect/http";

const httpRuntime = ManagedRuntime.make(FetchHttpClient.layer);

export interface HttpResult<A> {
  /** True for a 2xx status, like `Response.ok`. */
  readonly ok: boolean;
  readonly status: number;
  readonly body: A;
}

/**
 * Sends one request through HttpClient and reads the whole body, so plain async CLI code
 * can branch on the status the way it did with `fetch`. Transport failures reject.
 */
export function sendRequest<A>(
  request: HttpClientRequest.HttpClientRequest,
  read: (
    response: HttpClientResponse.HttpClientResponse,
  ) => Effect.Effect<A, HttpClientError.HttpClientError>,
  client: Layer.Layer<HttpClient.HttpClient> = FetchHttpClient.layer,
): Promise<HttpResult<A>> {
  const program = HttpClient.execute(request).pipe(
    Effect.flatMap((response) =>
      read(response).pipe(
        Effect.map((body) => ({
          ok: response.status >= 200 && response.status < 300,
          status: response.status,
          body,
        })),
      ),
    ),
  );
  return client === FetchHttpClient.layer
    ? httpRuntime.runPromise(program)
    : program.pipe(Effect.provide(client), Effect.runPromise);
}

export async function downloadVerified(url: string, expectedSha: string): Promise<Buffer> {
  const response = await sendRequest(HttpClientRequest.get(url), (result) => result.arrayBuffer);
  if (!response.ok) throw new Error(`Could not download ${url}: HTTP ${response.status}`);
  const bytes = Buffer.from(response.body);
  const digest = createHash("sha256").update(bytes).digest("hex");
  if (digest !== expectedSha)
    throw new Error(`Checksum mismatch for ${url}: expected ${expectedSha}, got ${digest}`);
  return bytes;
}
