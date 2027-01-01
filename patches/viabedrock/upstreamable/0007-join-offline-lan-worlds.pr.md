## Purpose

Show discovered Bedrock LAN worlds in a separate account-free browser under Server Lists.
Preserve each world's responder, network ID, nonce, and login mode through connection setup.

## Transport and identity

Ordinary Bedrock addresses and explicit `nethernet://` addresses use HTTP NetherNet.
LAN discovery and connections use NetherNet only.
Preserved upstream status classes remain unchanged and are not connected to StackAnvil queries.
The browser follows upstream's current Server Lists popup.
Standalone PR preparation requires the social, appearance, and core HTTP identity prerequisites recorded in `series.json`.

LAN and account-free HTTP connections use core's `AuthData.createSelfSigned`.
The HTTP offer and game login share the same token and key, including connections without LAN discovery metadata.
Online account connections retain their authenticated identity.
HTTP capability response nonces are retained with the signaling session and sent as the login `Nonce` claim.

## Credit

The complete datagram receive and the iOS `CONNECTRESPONSE` length repair are adapted from [Peaks2000's ViaFabricPlusPeaks](https://github.com/Peaks2000/ViaFabricPlusPeaks) under GPL-3.0-or-later.
The adapted files name the source commits and keep their copyright notices.

## Validation and remaining limits

The full stack replays and builds. The add-on suite passes after the transport changes.
Discovery and response tests cover advertisement parsing and incomplete native SDP answers.
The full stack replays and builds, and the add-on suite passes with the nonce claim path included in the signaling session.

Earlier owned BDS 1.26.51.1 controls rejected unsigned HTTP offers and accepted the shared self-signed identity through gameplay.
The offer and login identities matched, and both signatures validated.
Those observations do not establish live behavior on the updated upstream client.
Current-pin LAN discovery, online accounts, transfers, platform acceptance, and Iris remain unverified.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0007-join-offline-lan-worlds.patch#L6-L28)
