Keep the loading screen open until the destination terrain is ready. Start it once even when the server acknowledges travel before the first destination tick. Refresh the active camera preset before closing the screen.

## Verification

I compared Bedrock 1.26.70.3 and Java 26.4.1 on a local protocol 2259 server. Both clients sent the loading start, dimension acknowledgement, camera refresh and loading end in that order on each leg of a Nether round trip. The outward trip kept a custom front camera and the return kept a free camera. When a second transfer interrupted the first, both clients refreshed only the final destination.

The tests cover repeated readiness signals, replaced destinations and respawns without a loading screen ID. The full ViaBedrock suite passed. Terrain load times differ between clients, so the response to a form arriving early in the transition can still differ.
