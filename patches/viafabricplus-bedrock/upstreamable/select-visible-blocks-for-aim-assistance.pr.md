Use the server's aim-assist settings to rank visible blocks and actors.
Send the selected point to the input writer and use it for the local
pick. Verify the connection, actor lifetime, reach and visibility before
returning an assisted hit.

Tests switch between a cow and a stone floor, then remove the floor.
Local NetherNet comparisons on Bedrock 1.26.70.3 and Java 26.4.1 check
the selected block face, attack coordinates, server damage and misses.
An excluded wall blocked the cow. Clearing assistance restored ordinary
picking. A wider preset selected an off-center cow over an excluded floor.

The comparison uses a single adult cow and full blocks. Native tag and
family exclusions, multipart actors, liquids, debug cycling and control
scheme differences still need checks. Translated block shapes can differ
from native selection boxes.
