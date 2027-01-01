## Wake controls

Bedrock ignores early wake input while the player settles into bed. Use the local sleep timer for Escape and Leave Bed. Java Feel keeps both controls available immediately. The fade approximates the measured change in button contrast. The screen keeps Java's layout.

## Verification

- Ran matching night and morning cycles on a local NetherNet server with Bedrock 1.26.70.3 and Java 26.4.1.
- Timed Escape from the bed click. Both clients ignored five presses through 1,600 ms and requested a wake at 1,650, 1,700 and 1,800 ms. Java Feel accepted all eight presses.
- Clicked the button location at eight delays. Both clients ignored three clicks and accepted five, including a click during the fade. A forced morning wake still closed the screen after early input.
- Checked eight bedside layouts with early and accepted Escape. Both clients reported the same three exit heights and settled at the same positions. With the first wake request withheld, a second click sent no duplicate request in eight trials.
- The 1,650 ms boundary varied by a tick. One Java run stayed asleep at that delay. A repeat requested a wake on frame 33, one frame after the native reference.
- Clicked Leave Bed with the first wake request withheld. Java previously turned from 20° to 65.15° pitch in two of eight trials. After the fix, all eight repeated-click trials kept pitch at 20°, matching Bedrock. In eight more trials the first deliberate horizontal turn after mouse capture changed yaw by 12.75° without changing pitch.
- Set the sleeping percentage to 101 on a local NetherNet server. The native controls displayed the same guest explanation as Bedrock 1.26.70.3 on four nights and removed it on four forced morning teleports. Java Feel kept the action bar. Both runs matched the 24 player actions. The owner wording uses the world settings host check and still needs an owner comparison.
