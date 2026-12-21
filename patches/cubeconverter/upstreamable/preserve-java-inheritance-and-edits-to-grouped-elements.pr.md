<!-- full-pr-body -->
Keep omitted geometry absent so a child model can inherit it. Preserve explicitly empty arrays, let callers delete imported direction bindings, and keep nested groups in order when an earlier element disappears. Recompute implicit face UVs after a resize while preserving explicit or manually edited coordinates.

I imported and recompiled all 4,267 vanilla Java 26.4.1 models. Before this change, 3,845 models gained an empty `elements` array. After this change, none did. This check covers the presence of that field and does not imply byte-for-byte equality.

Four regression tests cover inheritance, texture removal, nested child order and resized faces.

The regression cases fail on master. This PR passes all 75 tests on each Gson variant in isolation. A three-minute CubeCraft replay in the Java client with all five changes passed pack loading and rendering checks. The replay checks integration. The regression tests exercise the specific edge cases.

Created with GPT-6.3 Astra in Codex.
