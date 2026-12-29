<!-- full-pr-body -->
Bedrock sends Wind Charged as effect 32 and Raid Omen as 36. Using Java's order makes Wind Charged show up as Raid Omen and shifts the next four effects.

Move Raid Omen after Infested in the Bedrock list. The Java registry stays unchanged.

## Verification

- Checked the order against recorded MobEffect IDs from BDS 1.26.71.1 (protocol 2259).
- Built the isolated change against the pinned upstream base.
- Ran a local regression test that resolves IDs 32 through 36 to their Java effect names through both mapping files.
