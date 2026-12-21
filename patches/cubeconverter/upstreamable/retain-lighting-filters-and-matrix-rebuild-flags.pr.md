<!-- full-pr-body -->
Controllers lost `filter_lighting` and `rebuild_animation_matrices`. Preserve the two optional flags with and without binding arrays. A missing flag stays distinct from an explicit false. Existing constructors remain available.

The [render controller reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/render_controller.v1.8.0?view=minecraft-bedrock-stable) lists both flags. REA confirmed the keys in Bedrock 1.26.70.3. The consumer still decides how to apply the flags.

Both Gson builds passed. A combined build read 105 CubeCraft render controllers and retained all 29 explicit matrix rebuild requests.

I replayed a recorded CubeCraft scene in the Java client with both Java and Bedrock feel using the combined patches. The replay checks integration only. The parser tests distinguish missing and explicit flags. Record patterns for BedrockRenderController must include the two new components.

Created with GPT-6.3 Astra in Codex.
