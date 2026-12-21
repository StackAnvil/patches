Keep each score in its named objective. Apply a player identity to every row with that ID, then restore each original target when the mapping ends. An unnamed score removal clears the ID across objectives.

Protocol 2259 carries one optional player ID per identity. The 1.26.70.3 client validates the full list before applying it. A malformed second entry must leave the first owner unchanged.

## Verification

`HudPacketsTest` covers named and global removals. `ScoreboardIdentityPacketTest` covers shared IDs, remapping, replacement and malformed batches. A Java replay switched between two objectives, updated two identities, renamed a player and restored the original names. Native multiplayer comparison remains open.
