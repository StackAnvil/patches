<!-- full-pr-body -->
A controller testing `math.sqrt(-1) == 0` took the wrong branch. Boxing or storing the result turned a domain error into zero. The same issue affected infinite results and comparisons after assignment.

Keep the float result across evaluation paths. Use float angle conversions, account for the difference between constant and runtime operands, and apply Bedrock's roll counts and bounds. The direct math binding now shares the engine’s angle, sign and clamp behavior.

I compared the standalone patch with entity animation controllers on BDS 1.26.71.1. All 559 trigonometry comparisons matched. Other fixtures covered domain errors, signed zero, inverted ranges and fixed dice. Random tests check the allowed range.

The Molang suites, both Gson distributions, the TeaVM browser build and the standalone upstream build passed.

Created with GPT-6.3-Astra in Codex.
