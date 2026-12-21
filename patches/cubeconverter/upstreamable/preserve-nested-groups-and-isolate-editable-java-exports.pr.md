<!-- full-pr-body -->
Adding one display context could erase the other imported poses. Populate the editable display map and keep nested group membership and order when assigning new element indices. Copy each Java model's texture dimensions so edits cannot change its source or sibling exports.

Both Gson builds passed regression tests for editing display contexts, nested groups and atlas dimensions. The combined build imported and compiled all 4,267 Java 26.4.1 vanilla model files. Previously, all 71 files with display settings exposed an empty display map. Adding a display context now keeps the original poses in all 71. The existing output differences in empty element lists, UVs and rotations remain outside this change.

I replayed a recorded CubeCraft scene in the Java client with both Java and Bedrock feel using the combined patches. The replay checks resource loading. Editing nested groups and display contexts is covered by the model tests.

Created with GPT-6.3 Astra in Codex.
