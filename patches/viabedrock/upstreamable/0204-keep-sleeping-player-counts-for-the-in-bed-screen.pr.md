## Suggested verification

Put two players to bed, then wake one. Check both counts on the remaining player's sleep screen.

## Local regression coverage

`SleepingPlayersTextTest`

The local NetherNet fixture dropped the first wake request and forced a morning wake. Bedrock 1.26.70.3 and Java 26.4.1 left the bed before the server replied in all eight trials. A second click sent no duplicate wake request. Each client released held use once and acknowledged the server wake once.

Both clients settled at the same bedside position. While the server still considered the player asleep, Bedrock moved back toward the bed on repeated corrections. Java stayed beside the bed. The correction path still needs comparison.

Across 16 bed entries per client, all 1,008 native and 1,004 Java sleeping frames reported zero motion. Each entry reported vertical collision once, on its first frame. The first movement away from the bed reported downward motion without adding the sideways distance to the exit.
