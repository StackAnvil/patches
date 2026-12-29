<!-- full-pr-body -->
A truncated game mode update can knock a player out of inherited spectator mode. Validate the entire packet before changing player or session state. The local and default packets contain one mode. The per-player update also requires the player ID and tick.

Built independently against upstream. A local packet test checks that truncated and trailing data in all three packets leave the spectator in place, send nothing to Java and allow the next valid default change through.
