# Write auth input flags without copying the enum

## Design constraint

The packet must keep its layout.
`EnumSet` iteration follows declaration order, so the new loop writes the same flag count and the same flag values in the same order as the old one.

## Validation

- The patch applies to the pinned upstream base without StackAnvil setup, and the upstream build passes.
- The full StackAnvil stack builds with this change. Its player input, prediction, and teleport tests pass.

## Limits

I found this by reading the code, not by profiling. It removes one array allocation per tick and does not change behavior.

🤖 Generated with [Claude Code](https://claude.com/claude-code)
