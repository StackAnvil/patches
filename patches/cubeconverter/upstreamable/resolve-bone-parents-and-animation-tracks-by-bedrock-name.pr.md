<!-- full-pr-body -->
Mixed-case parent links could leave children at the root, and the viewer skipped animation tracks that spelled a bone differently. Resolve references against the full skeleton. Repeated declarations contribute to a single bone, so referring back to an earlier declaration no longer creates a cycle. Each animation track contributes in Bedrock’s key order and position scripts see the current local pivot. Locator queries keep their exact spelling. When composition adds distinct names that differ only by case, tracks take the exact match and skip ambiguous references.

The Bedrock 1.26.70.3 reader accepts letters, digits, underscores, periods and hyphens in animation bone names. The viewer matched 1,342 visible client checks across the combined stack and 1,150 additional checks for repeated bone transforms, parents, bounds and locators. Another 264 cases used invalid keys. Bedrock left those clips unapplied and the decoder reported the offending key. I excluded four obscured markers.

Repeated declarations now update the affected cubes once. A later zero stops inflation on new cubes and preserves earlier ones. In a local synthetic test, a model with 16,000 declarations of one bone took 64 ms to parse, down from 3.24 s in the earlier revision.

The isolated build, both JSON test suites and the browser tests passed. The full stack also loaded all 552 clips from the 58 installed resource layers.

Created with GPT-6.3-Astra in Codex.
