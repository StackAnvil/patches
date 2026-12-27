<!-- full-pr-body -->
A reusable evaluator kept the last channel’s `this` value when the next expression supplied none. It also kept the math object that was bound at construction, even after the caller replaced or removed it.

Set the channel input for each call and resolve the math extension when a group first uses it. Keep the extension while the underlying binding stays the same. Snapshot evaluations keep their original scope.

The regression tests failed on both stale values before the fix. They cover ordinary and revisioned scopes, group restarts, boxed and numeric calls, and interpreted expressions. Both Molang suites, both Gson distributions and the standalone build passed.

This checks the Java evaluator’s lifetime contract. A native client cannot exercise host-side scope rebinding.

Created with GPT-6.3-Astra in Codex.
