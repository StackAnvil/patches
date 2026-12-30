Complete the remaining compatibility work for Bedrock 1.26.70.
Upstream [#522](https://github.com/ViaVersionAddons/ViaBedrock/pull/522) supplies protocol 2259 and the generated data.

The remaining changes validate dimension bounds, accept all 57 player UI inventory entries, and preserve legacy block connections.
They also decode resource-pack response variants, supplement generated packet IDs from matching schemas, and share actor swing encoding.
Read the block type and pack UUID after the seat pose. Bedrock 1.26.70.3 accepted all four seated spawns with these fields and rejected the shorter packet. The codec test checks that the next spawn field stays aligned.
The converted vanilla pack retains its native glyph images.

Sources and asset hashes remain in `Data Asset Sources.md`.
Dimension bounds also use the earlier native Hive fixture.
The native BDS 1.26.60.6 inventory fixture establishes the 57-entry capacity.
Experimental fallbacks do not establish complete native parity.
