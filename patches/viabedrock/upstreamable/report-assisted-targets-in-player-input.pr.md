A platform can supply a world point for assisted interaction. The input
writer uses the player's current position to calculate pitch and yaw.
When the platform releases the point, the writer resumes sending the
last rendered camera rotation.

A regression test moves the player toward a fixed floor target and
then clears the target. On a local NetherNet server, Bedrock 1.26.70.3
and Java 26.4.1 sent assisted pitches within 0.00001 degrees of each
other after selection settled. The visible pitch stayed near eight
degrees. The first matching frame varied between clients.

Use the server's aim-assist settings to rank visible blocks and actors.
Send the selected point to the input writer and use it for the local
pick. Verify the connection, actor lifetime, reach and visibility before
returning an assisted hit.

Tests switch between a cow and a stone floor, then remove the floor.
Local NetherNet comparisons on Bedrock 1.26.70.3 and Java 26.4.1 check
the selected block face, attack coordinates, server damage and misses.
An excluded wall blocked the cow. Clearing assistance restored ordinary
picking. A wider preset selected an off-center cow over an excluded floor.

In a separate Survival world, both clients aimed at the top face of
water and lava sources four blocks ahead. Each client filled a single
empty bucket twice per fluid. The server replaced the selected slot
and removed the source once per click. The transaction bodies matched
apart from the request IDs. Before the fix, Java targeted the rendered
water surface and sent a use in air.

With custom camera presets, excluding the stone tag blocked both stone
and andesite. Excluding the stone identifier alone allowed andesite.
Iron stayed selectable through three preset changes. Both clients
kept the same target for the first 53 inputs after each change.
A separate preset gave the stone tag zero priority and stone itself
priority 60. Both clients selected stone and ignored andesite.
The first input after a target disappears can still differ.

At water depths 0 through 7, both clients aimed at the top of the cell.
The seven clicks at depths 0 through 6 produced the same transaction
bodies apart from request IDs. Only the source filled the bucket.
The reported pitch differed by one float step.

With Show Debug Render enabled, a private Java replay kept the target
marker and attack on the same three of seven attempts. The Java selector
matched Bedrock 1.26.70.3 in 256 cases with up to four actors and
480 cases with up to 64 actors, including tied scores. The larger cases
used supplied actor positions and scratch storage for the native sort.
The replay used an edited packet flag. Live debug rendering still needs
a comparison.

Custom tags, actor families, multipart actors, flowing and waterlogged
blocks, and control schemes need further checks. Translated block shapes
can differ from native selection boxes.
