<!-- full-pr-body -->
The Bedrock settings screen offers an experimental features switch, but the add-on never reads its value. Remove the switch, its accessor and its English label so the screen only offers settings that affect the game.

## Verification

- Checked current upstream for callers of the setting and found none.
- Built the isolated change and verified that the English language file still parses and retains the default port label.

I did not open the settings screen in a running client.
