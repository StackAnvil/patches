## Purpose

Report the actor under the player's crosshair to the server, as the native client does. BDS uses this target to set the player's interact text (`INTERACT_TEXT` actor data) for the hovered actor and the held item. Before this change, the hotbar `InteractUpdate` always named no target, so the server never offered an interaction.

## Design

- A Java client sends nothing when its crosshair target changes. A client that knows its target reports it on the `viabedrock:hovered_actor` channel: the Java entity id, and the hit point relative to that entity, as Java's interact packet carries it.
- ViaBedrock resolves picking hitboxes to their actor and sends `InteractUpdate` with the runtime id and hit point when the hovered actor changes.
- The hotbar `InteractUpdate` names the hovered actor too, so the server updates the interact text when the held item changes.
- `ClientPlayerEntity#interactText` exposes the server's answer.

Clients without the channel behave as before.

## Validation

A native 1.26.60.5 capture against BDS sent `InteractUpdate` for cow 174 at hit point (20.5, 102.19, 22.95). BDS then set `INTERACT_TEXT` to `action.interact.feed` while the player held wheat. With the add-on, the hotbar and hover updates carry the same target.
