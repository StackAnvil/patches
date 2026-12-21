<!-- full-pr-body -->
CubeCraft uses expressions for bed colors and the sheen on its logo. The parser discarded these expressions before a renderer could evaluate them.

Keep the authored RGBA channels for the [render controller color fields](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/render_controller.v1.8.0?view=minecraft-bedrock-stable). Missing channels remain unset. Renderers still need to evaluate the expressions.

Existing constructor signatures remain available. The new record component changes equality and record patterns. Callers that destructure the record must include the colors component.

Both Gson builds passed tests for partial tints, numeric channels, expressions and controllers with and without arrays. The combined build read six color declarations from the recorded CubeCraft packs. REA confirmed a reference to the overlay key in Bedrock 1.26.70.3.

Created with GPT-6.3 Astra in Codex.
