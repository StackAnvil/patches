Place boats on water for Java players. Java places a boat from its own fluid ray and sends only an air use, and BDS never placed boats from that. A native 1.26.60.5 client sends a block use on the water block it looks at, face up with the hit point, before its air use. BDS places the boat from that block use.

For a boat or raft in the main hand, walk the blocks along the Java view ray within the 5.7-block interaction range. Stop at the first non-air block unless it is water, and send the native block use on the first water block before the air use.

Validation: a native capture clicked block (60, 100, 63) at hit point (0.5, 1.0, 0.306) from eye (60.5, 102.62, 60.5) at pitch 30. `BoatPlacementTest` replays it and checks that solid blocks and the reach stop the ray. On the lab BDS, the add-on placed no boats in six tries before the change and six of six after, at pitch 30, 20 and 45.

Limits: boats placed on land still use the Java block use. Waterlogged blocks do not count as water.
