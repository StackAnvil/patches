<!-- full-pr-body -->
ViaBedrock advertises gzip and deflate, but HttpURLConnection returns the encoded response body. Passing those bytes directly to the ZIP reader can make a valid pack look like it has no manifest.

Decode gzip and deflate before opening the ZIP. Leave uncompressed responses unchanged and report unsupported encodings as download errors.

The upstream build and Checkstyle passed. Seven local tests on Java 17 covered gzip, deflate, identity, an absent Content-Encoding header, unsupported encoding and malformed compressed responses.

Created with GPT-6.3 Astra in Codex.
