Give the server time to provide the spawn position before requesting automatic respawn. Cancel the request if travel or revival supersedes it. Acknowledge revival before acknowledging the dimension, even if Java has already loaded the destination terrain.

## Verification

I compared Bedrock 1.26.70.3 and Java 26.4.1 on a local protocol 2259 server with immediate respawn enabled. Each of three same-world deaths produced a respawn action followed by a single camera refresh. Death in the Nether produced a respawn action, camera refresh, dimension acknowledgement and final camera refresh. Neither client reported a loading screen for the return without an ID.

The regression test delivers terrain readiness before the spawn position and repeats it after revival. Java can send both acknowledgements in one tick. The native run spaced them apart.
