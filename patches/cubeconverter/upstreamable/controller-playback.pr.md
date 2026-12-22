<!-- full-pr-body -->
Keep transition order and state changes local to each actor. Apply exit and entry scripts around a single transition per update.

Layer 4 of 8 targets `feat/molang`.

Built on Java 17 with both standard Gson and ViaVersion Gson. Tested first-match transitions, script ordering, variable remapping, reset and blend weights. The combined stack sampled 167 real controller definitions using zero-valued script inputs. StackAnvil keeps server-driven playback.

Created with GPT-6.3 Astra in Codex.
