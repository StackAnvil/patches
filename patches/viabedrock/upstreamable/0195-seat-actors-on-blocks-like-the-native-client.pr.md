## Suggested verification

Seat a player on a block and check position and posture. Replace the seat, then change the original block. The player should stay seated. Change the supporting block’s orientation and check that the player stands up without a position jump. Repeat with an explicit seat removal.

## Local regression coverage

`PassengerOfBlockPacketsTest` covers entry, replacement, pending sections, orientation changes and removal. A separate comparison matched 14 supplied protocol 2259 palette entries against the Bedrock 1.26.70.3 compound tag routine. The comparison used supplied tag trees. Live support changes on an authored seat still need verification.
