## Suggested verification

Request two served packs by different URLs. Confirm that each returns its own bytes and an unknown URL returns neither.

Accept a server pack and reload its resources. Check that the client reads the pack without a loopback HTTP request.

## Local regression coverage

`ServedResourcePacksTest`
