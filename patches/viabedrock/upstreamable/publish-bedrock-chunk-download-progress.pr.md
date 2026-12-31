## Download progress

Publish an immutable snapshot of pack and byte counts for the active connection. The client can read it without iterating the event loop's download table. Partial replacements and repeated chunks must not inflate progress.

## Verification

- Ran the download tracker tests with out-of-order chunks, duplicate input, a replaced transfer and two concurrent packs.
- Delayed one chunk in a local NetherNet fixture. Bedrock 1.26.70.3 and Java 26.4.1 requested all 24 and 105 indexes once per transfer. Both limited outstanding requests to 100 and waited for the missing chunk before acknowledging completion.
- Checked the received byte ranges and the archive digest for each transfer.

This snapshot covers packet transfers. HTTP downloads use a separate path.
