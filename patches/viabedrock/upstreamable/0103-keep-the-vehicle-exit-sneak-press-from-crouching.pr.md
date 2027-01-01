## Purpose

Sneaking to leave a vehicle no longer leaves the player crouching at the exit, as on the native client.

## Design

The native 1.26.60.5 client consumes the sneak press that leaves a vehicle. The player stands at the exit and does not crouch until the key is pressed again. Java crouches while the key stays held after the server unlinks the rider. The input filter now drops a sneak that started while the player was a passenger once the player is on foot, until the key is released.

## Validation

Paired horse exits against BDS 1.26.66.1 with the sneak key held for 300 ms. Native sent no sneak or raw sneak flags after its stop-riding interact. The add-on now sends none either, and BDS accepted eight of eight exits.

## Limits

A sneak held while the server mounts the player also counts as the dismount press.
