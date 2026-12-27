<!-- full-pr-body -->
A read-only texture choice could display the next pose one frame early. An overridden material or an unused array entry could also change the actor’s variables.

The new layer overload runs the host’s animation step once between selection and drawing. The preview uses it to keep geometry, textures, tints, visibility and materials in the order observed in Bedrock. The original callback overload finishes each draw before checking the next condition. Each shading callback sees its own layer’s texture arrays. Composed bones that differ only by case keep separate visibility and material results.

I compared the same controller files on Bedrock 1.26.70.3 and in the browser runtime. All 4,328 readable markers matched across 23 runs covering traversal order, material grouping, variable writes, color sampling and empty hands. I excluded 88 hidden markers and supplied the fixture actor’s health to the browser. Separate fixtures checked array slots and pre-animation values. These tests compare script results. They do not establish shader parity.

I added regressions for sequential callback hosts, renderer failures that used to rewind animation and equipment retries that reused the wrong slot. The tests passed with both Gson distributions and the actor preview. I also ran all 35 browser tests on the isolated PR.

Created with GPT-6.3-Astra in Codex.
