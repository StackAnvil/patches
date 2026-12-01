## Purpose

Let a client draw Bedrock boss bars with the native tint instead of Java's fixed colored textures. ViaBedrock sends a snapshot of each shown bar's tint on `viabedrock:boss_bar_tints_v1`, keyed by the Java boss event id, only when the client registers that channel.

## Evidence

The 1.26.60.5 client tints one gray bar with the RGBA from its color map at `0x144b583f0`. A native client joined to BDS 1.26.66.1 drew the dragon (purple) as (236, 0, 236) and the Wither (rebecca purple) as (94, 47, 142): the gray bar's 236 row times the tint.

## Testing

`BossBarTintTest` covers the tint table and the payload round trip.
