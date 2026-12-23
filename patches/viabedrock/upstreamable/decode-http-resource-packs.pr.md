<!-- full-pr-body -->
ViaBedrock asks for gzip and deflate but passes the HTTP response straight to the ZIP reader. When a CDN compresses a pack, this can look like a missing manifest. The preliminary HEAD request also rules out servers that omit Content-Length or only support GET.

This uses one GET per pack and decodes the response before opening the ZIP. Both HTTP and game-protocol downloads share a 1 GiB limit per connection. HTTP downloads count decoded ZIP bytes as they arrive. A failed attempt releases its share before the game protocol retries.

The upstream build and Checkstyle passed. Local tests covered chunked responses, gzip, deflate, invalid encodings and budget recovery. With the full StackAnvil stack and an empty cache, Galaxite loaded all 21 packs without a game-protocol retry. That run also included separate ZIP reader changes, so it does not isolate the cause of the original failure.

Created with GPT-6.3 Astra in Codex.
