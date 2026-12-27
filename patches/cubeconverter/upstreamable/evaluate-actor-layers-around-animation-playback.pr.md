<!-- full-pr-body -->
A read-only texture choice could display the next pose one frame early. An overridden material or an unused array entry could also change the actor’s variables.

The new layer overload runs the host’s animation step once between selection and drawing. The preview uses it to keep geometry, textures, tints, visibility and materials in the order observed in Bedrock. The existing callback overload remains available.

I compared the same controller files on Bedrock 1.26.70.3 and in the browser runtime. All 2,028 readable markers matched across 11 runs covering traversal order, variable writes, color sampling and empty hands. I excluded 84 hidden markers. Separate fixtures checked array slots and pre-animation values. These tests compare script results. They do not establish shader parity.

The regression suite covers both Gson distributions, the actor preview, and hosts using the resource API.

Created with GPT-6.3-Astra in Codex.
