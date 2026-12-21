<!-- full-pr-body -->
Conditional armor bindings were lost during parsing. Clients can now read the item conditions in declaration order along with equipment flags, effect bindings, spawn egg settings and version metadata.

Keep public variables and offscreen and held-item expressions available to the client. Accept lowercase axis suffixes and scalar attachable pre-animation scripts. Existing constructors remain available.

The [actor schema](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/visualreference/actor_resource_definition.v1.26.0?view=minecraft-bedrock-stable) and [attachable reference](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/attachablereference/examples/attachabledefinitions/attachable?view=minecraft-bedrock-stable) describe the fields. REA confirmed the geometry query, offscreen and held-item keys in Bedrock 1.26.70.3. Expression evaluation stays with the client.

Both Gson builds passed. A combined build parsed 750 client entities and 23 attachables from CubeCraft, including 13 explicit item bindings and 465 offscreen bone update expressions.

I replayed a recorded CubeCraft scene in the Java client with both Java and Bedrock feel using the combined patches. The scene included badger and robot buddies with offscreen expressions. The parser tests check the expressions independently of client timing. Record patterns for Scripts must include the added components.

Created with GPT-6.3 Astra in Codex.
