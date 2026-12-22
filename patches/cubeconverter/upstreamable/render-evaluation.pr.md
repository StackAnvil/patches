<!-- full-pr-body -->
Resolve arrays before evaluating ordered material and texture bindings. Leave GPU and resource policy to the renderer.

Layer 5 of 8 targets `feat/controller-playback`.

Built on Java 17 with both standard Gson and ViaVersion Gson. Tested array binding before selection, repeated material declarations, visibility and texture order. The combined stack exercised 223 real controller definitions with placeholder query values. REA confirmed controller lighting and rebuild fields on Bedrock 1.26.70.3.

Created with GPT-6.3 Astra in Codex.
