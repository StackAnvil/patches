<!-- full-pr-body -->
A creeper can keep flashing after the player backs away. Bedrock clears `IGNITED` when the fuse stops, but Java treats `IS_IGNITED` as permanent ignition. Drive `SWELL_DIR` from the Bedrock flag and leave `IS_IGNITED` false so the creeper can shrink again.

Adapted from [Peaks2000’s implementation](https://github.com/Peaks2000/ViaBedrock/commit/1e8a269e2b8ec238fdc545603e70050e10f1bc72).

Built independently against upstream. A local metadata test checks both starting and stopping the swell. To verify in game, approach a creeper and back away before it explodes.
