## Suggested verification

Change actor flags and scale at a retained input tick. Check that replay starts on the next input and that unrelated metadata preserves the replayed values. Repeat with an expired tick and a missing binding.

## Local regression coverage

`ActorMetadataCommandTest`, `PhysicalReplayContextTest`, `PhysicalReplayHistoryTest`
