<!-- full-pr-body -->
A controller using `Array.parts` for several resource types could pick a material name as its geometry. An empty texture array could also abort the whole frame.

Resolve geometry, material and texture arrays separately. Validate references before replacing the binding. All Molang paths now share the [documented index rules](https://github.com/Mojang/bedrock-samples/blob/v1.26.70.3/documentation/Molang.html) and evaluate the index once even when the array is empty. Bone patterns ignore case and later declarations still override earlier ones.

I joined a local BDS 1.26.71.1 world with Bedrock 1.26.70.3 and loaded the same fixture in the standalone library. Shared names, nested arrays, negative and wrapped indices selected the expected texture. The actor with no texture drew nothing and produced no model in `ActorRenderContext`. A second fixture confirmed that `BODY` and `B*` matched `body` and a later hide rule won.

Both Gson distributions, the Molang suites and the isolated upstream build passed.

Created with GPT-6.3-Astra in Codex.
