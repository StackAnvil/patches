## Purpose

Report the actor under the player's crosshair to the server, as the native client does. BDS uses this target to set the player's interact text (`INTERACT_TEXT` actor data) for the hovered actor and the held item. Before this change, the hotbar `InteractUpdate` always named no target, so the server never offered an interaction.

## Design

- Clients that support `viabedrock:hovered_actor` report the Java entity ID and the hit point relative to the entity. ViaBedrock resolves picking hitboxes to their actor.
- ViaBedrock sends `InteractUpdate` when the target changes. If the server updates that actor's metadata, ViaBedrock reports the current hit point once at tick end. Moving the crosshair within one actor only updates the cached hit point.
- The hotbar `InteractUpdate` names the hovered actor too, so the server updates the interact text when the held item changes.
- `ClientPlayerEntity#interactText` exposes the server's answer.

Clients without the channel behave as before.

## Validation

A native 1.26.60.5 capture against BDS sent `InteractUpdate` for cow 174 at hit point (20.5, 102.19, 22.95). BDS then set `INTERACT_TEXT` to `action.interact.feed` while the player held wheat. With the add-on, the hotbar and hover updates carry the same target.

In a local BDS fixture, Bedrock 1.26.70.3 and Java 26.4.1 each sent eight updates for eight name changes on the targeted armor stand. Neither sent an update for moving or rotating that stand alone.
