CubeCraft returns plain ZIP bytes with the `aws-chunked` label. Request identity encoding and read the pack in one GET, even when the response omits its length.

HTTP and game-protocol downloads share a 1 GiB budget per connection. A failed HTTP attempt releases only its own reservation so the game protocol can retry.

Local regressions cover the single GET, failed reservations, retries and the combined limit across packs.
