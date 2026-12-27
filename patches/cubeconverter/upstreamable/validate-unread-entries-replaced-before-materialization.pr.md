<!-- full-pr-body -->
Editing an unread ZIP entry let `materialize()` succeed on input it would reject before the edit. Keep the edit visible and validate the original alongside other shadowed entries. Files that were already read need no extra decompression.

I extended the checksum test with an edit before the first read. It failed before this change. Both pack I/O suites, the API comparison and the standalone build passed. This covers the archive API and has no visible client change.

Created with GPT-6.3-Astra in Codex.
