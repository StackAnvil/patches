## Download progress

Publish an immutable snapshot of pack and byte counts for the active connection. The client can read it without iterating the event loop's download table. Partial replacements and repeated chunks must not inflate progress.

## Transfer checks

- Ran the download tracker tests with out-of-order chunks, duplicate input, a replaced transfer and two concurrent packs.
- Delayed one chunk in a local NetherNet fixture. Bedrock 1.26.70.3 and Java 26.4.1 requested all 24 and 105 indexes once per transfer. Both limited outstanding requests to 100 and waited for the missing chunk before acknowledging completion.
- Checked the received byte ranges and the archive digest for each transfer.

This snapshot covers packet transfers. HTTP downloads use a separate path.

## Server pack downloads

Show the number of completed packs, the downloaded size and a progress bar on the Java connection screen. Escape activates the existing Cancel button while a Bedrock pack transfer is in progress. The button must be active, visible and use the standard cancel label.

## Screen checks

A local NetherNet fixture delayed one chunk of a 24-chunk archive for 15 seconds. Bedrock 1.26.70.3 showed 0 of 1 packs and 2.2 MB of 2.3 MB. Java 26.4.1 originally kept the generic joining message and ignored Escape.

The updated client showed the same counts and sizes. Escape and a separate click on Cancel both returned to the multiplayer screen. Neither session sent a download completion response or entered gameplay.
