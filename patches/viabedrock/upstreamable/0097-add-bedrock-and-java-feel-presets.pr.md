## First Bedrock join

The add-on asks for a feel preset before the connection negotiates optional payloads. It stores the choice marker alongside the individual settings so a reconnect cannot undo later customizations. Selecting a preset in Settings also counts as a choice.

## Suggested verification

With a fresh profile, browse the server list and join a Java server. Neither action should show the prompt. Start a Bedrock join, press Escape, and try again. Choose **Bedrock feel (Recommended)** or **Java feel** and check that the same join continues. Restart and join another Bedrock server. The prompt should stay dismissed. Repeat with the other preset on a fresh profile.

Switch between the two feel presets and reopen the options screen. Check that manual overrides persist. Disable one HUD scene and confirm that the client skips its payload while enabled scenes still update.

## Local regression coverage

`FeelPresetTest`, `OptionalPayloadTest`
