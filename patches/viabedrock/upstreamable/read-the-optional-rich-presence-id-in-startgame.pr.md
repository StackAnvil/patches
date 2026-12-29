<!-- full-pr-body -->
When a server supplies a rich presence override, ViaBedrock reads the override flag as the string length. That shifts the rest of StartGame, including the managed chat settings and the server, scenario, world and owner IDs.

In protocol 2259, the presence configuration and its [rich presence ID](https://mojang.github.io/bedrock-protocol-docs/1.26.70-preview.26/types/presence-config/) are independently optional. Read the inner flag only when the configuration exists, then read the string only when that flag is set.

## Verification

- Built the isolated change against ViaBedrock main.
- Ran a local packet test with no presence configuration, a configuration without an override, and a configuration with an override. All three cases preserved managed chat and all four following strings, with no unread bytes.

The packet fixture stays in the local patch stack. I did not run a live join.
