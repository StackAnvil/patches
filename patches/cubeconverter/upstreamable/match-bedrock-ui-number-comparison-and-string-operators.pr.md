<!-- full-pr-body -->
The same HUD could show an extra icon, hide a tooltip or round a negative count differently from Bedrock. In a client actionbar fixture, removing `!js.` from `!js.5.80000114440918` produced 5. The comparison with a threshold of 5 only passed after the input changed to `!js.6.1`.

The evaluator now distinguishes typed values from text produced by string operators. It also handles byte precision, unpadded widths, string division and comparison tokens. Inclusive comparisons use a separate equality test, such as `(a < b or a = b)`.

I used REA to check the client’s token reader and operator dispatch. Across 16 HUD fixtures on Bedrock 1.26.70.3, the evaluator matched 5,952 readable markers. I excluded 192 markers where a malformed condition and its negation gave the same result. The regular and relocated Gson tests and the public API check passed.

Created with GPT-6.3-Astra in Codex.
