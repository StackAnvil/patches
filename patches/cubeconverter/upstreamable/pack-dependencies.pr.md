<!-- full-pr-body -->
Order manifest dependencies by exact UUID and version. Reject missing packs and cycles before loading resources.

Layer 6 of 8 targets `feat/render-evaluation`.

Built on Java 17 with both standard Gson and ViaVersion Gson. Checked missing versions, repeated UUIDs across versions, duplicates and cycles. Verified load order with 32 vanilla model layers.

Created with GPT-6.3 Astra in Codex.
