Minehut's Bedrock endpoint sends a Geyser skull pack with its manifest and assets inside `skull_resource_pack/`. The download passes its advertised SHA-256 check, but ViaBedrock rejects the archive before world join.

Normalize a single manifest directory before parsing the pack. Preserve asset and subpack paths, prefer an explicit root manifest, and reject ambiguous archives containing multiple nested packs.

Validation: targeted archive and subpack tests cover relative asset preservation, unchanged source content, root precedence, and ambiguity rejection. The raw server archive remains a private fixture.

Enchanted exposes another archive layout: stored ZIP entries with data descriptors.
The downloaded archive has 73 entries, including 58 files, and passes its CRC checks.
Java's streaming reader rejects it before resource negotiation can finish.

Read the central directory with the existing Commons Compress dependency and an in-memory seekable channel.
Keep physical entry order, normalized paths, entry sizes, and CRC checks.
Read each entry only up to its declared size, so a forged size cannot inflate a small archive until the heap runs out.
[Apache's ZIP guide](https://commons.apache.org/proper/commons-compress/zip) explains why a seekable reader handles these descriptors reliably.
Reject archives whose declared entries expand beyond 1 GiB before inflating any entry.
Count every pack of a connection, from the game protocol or HTTP, against a shared 1 GiB download budget before allocating it.
Read an HTTP response only up to the length that its HEAD request reported.
Request the archive without gzip or deflate coding, because `HttpURLConnection` does not decode them and a compressed CDN response previously failed and fell back to the game protocol.
The largest recorded server pack is a 65 MB archive, so these limits stay far above real packs.

The regression includes a stored entry whose payload is another ZIP, with embedded header and descriptor signatures.
It also rejects changed payload bytes.
Further regressions cover the expanded archive limit, the shared download budget, a chunked HTTP response longer than expected and a server that compresses accepted responses.
The private server archive reproduces the original exception and loads all 58 files with the new reader.
All four projects build successfully, with 2,133 passing tests and 152 optional skips.
A fresh live Enchanted run loads the pack and reaches its authored hub UI.
The UI still has presentation problems, but its response button initiates a server transfer.
The archive fix does not establish UI or destination-world parity.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0063-load-archives-with-a-single-pack-directory.patch#L6-L50)
