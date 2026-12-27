<!-- full-pr-body -->
The viewer could leave a controller stuck on its first state because it supplied the wrong clock to transition scripts. Give each actor its last sampled clip time and bind the outgoing state while evaluating transitions. Evaluate weights in playback order, keep the first frame of a new clip and retain the selected child state when its parent restarts.

Keep a crossfade active when its last key has a nonzero weight. End it on a sampled zero so that later keys cannot bring back a finished state.

Read variable curves in the order Bedrock uses for JSON member names. Computing the remaining distance to the upper key also matters when a script tests the result for equality.

I checked the viewer against Bedrock 1.26.70.3 with two clips fixed at 0.25 and 0.75 seconds. All 48 checks matched when I swapped the order. The 24 root and pre-animation checks and 48 remap checks also matched. All 72 checks on scalar and keyed crossfades agreed with the sampled marker positions. The regression tests cover rewinding, empty lists, missing references and nested weights.

Both Gson suites, the standalone upstream build, API compatibility checks and all 29 standalone browser tests passed.

Created with GPT-6.3-Astra in Codex.
