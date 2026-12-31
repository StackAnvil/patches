## Suggested verification

Put two players to bed, then wake one. Check both counts on the remaining player's sleep screen.

## Local regression coverage

`SleepingPlayersTextTest`

The local NetherNet fixture dropped the first wake request and forced a morning wake. Bedrock 1.26.70.3 and Java 26.4.1 left the bed before the server replied in all eight trials. A second click sent no duplicate wake request. Each client released held use once and acknowledged the server wake once.

Before the fix, Java ignored corrections between the local request and the server wake. In all eight repeated trials, both clients returned to the bed on correction and settled at the same bedside position. Both reported the same six heights during a full descent between corrections. An early correction can still skip the initial lift on Java.

Across 16 bed entries per client, all 1,008 native and 1,004 Java sleeping frames reported zero motion. Each entry reported vertical collision once, on its first frame. The first movement away from the bed reported downward motion without adding the sideways distance to the exit.

Across six native runs, all 81 wake actions refreshed the selected camera perspective once. Java sent 16 refreshes for 16 actions in each of two delayed wake runs. Both clients kept the selected third-person setting while asleep. The packet does not distinguish front and rear views.

On four forced wake teleports, both clients released the held interaction within 1 ms of movement input. The 24 action payloads matched through four daytime refusals and three nighttime reentries. In eight other layouts, seven Java presses lasted until wake and one ended before bed entry.

Clients with a localized disabled-sleep notice can replace the temporary action bar. The existing message remains available when the platform does not provide the notice or its labels are unavailable.
