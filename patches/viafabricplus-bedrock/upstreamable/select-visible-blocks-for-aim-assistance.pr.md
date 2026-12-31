Use the server's aim-assist settings to select visible blocks in the
translated world. Sample the player and held item on the client thread.
Share the selected point only with the connection that owns the view.

The regression test switches from angle to distance mode and removes
the floor. A local NetherNet comparison used third-person and free
cameras on Bedrock 1.26.70.3 and Java 26.4.1. Both clients selected
the same floor cells, released them on clear and hit the centered
adult cow after each clear. The test covered 320 settled player inputs
per camera on each client.

Actor ranking, native block tags, debug target cycling and pointer
steering still need separate comparisons. Translated block shapes
can differ from the original selection boxes.
