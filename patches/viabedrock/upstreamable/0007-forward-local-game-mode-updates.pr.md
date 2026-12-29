Reject incomplete game mode packets and unexpected trailing bytes before applying any changes. A truncated update could otherwise switch a spectator out of their inherited mode.

The local packet fixture checks all three mode packets and verifies that the next valid default change still reaches the player.
