<!-- full-pr-body -->
All 21 Galaxite packs in a fresh lobby join had a manifest inside a directory. ViaBedrock only checks the archive root, so it reported a missing manifest for each pack.

Use the directory containing the only nested manifest as the pack root. Prefer an existing root manifest and reject archives with multiple candidates. Textures and subpack files keep their relative paths.

The upstream build and Checkstyle passed. I ran three local tests against the upstream checkout for relative asset paths, root precedence, ambiguous archives and a legacy manifest inside a CDN ZIP.

Created with GPT-6.3 Astra in Codex.
