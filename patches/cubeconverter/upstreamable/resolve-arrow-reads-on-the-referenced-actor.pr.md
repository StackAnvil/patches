<!-- full-pr-body -->
An equipped item could read its own variables when it asked for the owner’s. Bind `c.owning_entity` in the viewer and resolve arrow reads against the referenced actor. Hosts can supply `new JavaValue(actorScope, actor.scripts().variables())`. The existing opaque-object constructor still passes the entity to query callbacks.

I checked [public variable access](https://learn.microsoft.com/en-us/minecraft/creator/documents/molang/syntax-guide?view=minecraft-bedrock-stable#public-variables) with six custom helmets in Bedrock 1.26.70.3. Each selected a texture based on a read from its armor stand. The same packs produced the same selections in CubeConverter for live owner queries, nested fields, private values and malformed declaration tables. REA confirmed the switch to a separate evaluation context and the rejection of cross-actor writes.

The interpreter, generated evaluator, both Gson distributions and the standalone build passed. The browser test requires an equipped effect to read a public variable set by its parent setup script.

Created with GPT-6.3-Astra in Codex.
