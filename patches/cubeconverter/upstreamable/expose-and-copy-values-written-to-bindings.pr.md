<!-- full-pr-body -->
The interpreter and compiled evaluator could write different variables and still pass the side-effect comparison. Both maps were empty because mutable bindings inherited the default implementation of `entries()`. Temporary values stored in slots were also lost when copying bindings.

The new tests exercise writes through a script, copies in both directions, read-only views, and removals from cloned case-insensitive maps. All three failed before the fix. I ran both Molang engines, the API comparison, the standalone build, and the 29 browser tests. I also checked that scalar conditions on stored bone results still agree with Bedrock 1.26.70.3.

Created with GPT-6.3-Astra in Codex.
