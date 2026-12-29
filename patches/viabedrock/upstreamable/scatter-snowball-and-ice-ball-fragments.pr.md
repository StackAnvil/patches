<!-- full-pr-body -->
Snowball and ice ball fragments overlap and look like one falling item when they hit a wall. Set particle speed to 0.1 so the fragments separate. Each server event still produces one fragment.

The existing comparison with Bedrock 1.26.70.3 showed a wider spread on Bedrock. This change fixes the overlap without trying to match the exact trajectories.

## Verification

- Built the isolated change against the pinned upstream base.
- Ran both local projectile mapping tests. Each event selects the expected item and emits a single fragment with nonzero speed.
- No new in-game capture was taken.
