<!-- full-pr-body -->
Geometry, actor and sound readers each had their own loops for finding fields, applying defaults and interpreting expressions. This change moves those operations into reusable codecs and keeps format-specific rules next to the fields they affect.

Render visibility can now be decoded separately from MoLang compilation. Actor bindings still accept multiple names, visibility references require one, and sound samples carry positional state only within their own event. The Java item reader separates authored fields from editing and preserves custom display contexts and face extensions.

Across the changed production files, PMD 7.30.0 reports that summed cognitive complexity falls from 748 to 532 for format code, including the new Java item definitions. The shared JSON, Bedrock and MoLang codecs rise from 104 to 194. The combined score falls from 852 to 726.

## Verification

- Passed 204 packaged tests per Gson variant against each of Mojang bedrock-samples v1.21.80.3 and v1.26.70.3.
- Built the TeaVM viewer and passed all 24 Playwright tests.
- Added regression tests for UV defaults, nested error paths, controller references, sound state and Java model round trips.

Created with GPT-6.3 Astra in Codex.
