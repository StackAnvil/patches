## Suggested verification

Delay the server block update after placement. Check when the client acknowledges the prediction for accepted and rejected placements.

While bridging, place a second block against the first before its confirmation arrives. Confirm only the first block and wait past the settle interval. The second prediction must stay visible until its own update or timeout.

## Local regression coverage

`BlockPredictionQueueTest`
