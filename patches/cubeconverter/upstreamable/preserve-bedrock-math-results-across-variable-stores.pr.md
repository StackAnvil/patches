<!-- full-pr-body -->
A render controller evaluating `math.sqrt(-1) == 0` took the wrong branch. Keep non-finite results inside an expression and convert them to zero on assignment. Also match Bedrock’s float angle conversions, runtime operand rules and dice bounds.

I checked the assignment boundary with a two-texture actor fixture in Bedrock 1.26.70.3. Initialization, pre-animation and animation controller entry scripts all read back zero for stored domain errors. This held for both actor and temporary variables. BDS 1.26.71.1 retains those errors across assignment, so the client determines the behavior here.

I compared the standalone patch with 559 trigonometry checks in BDS animation controllers. All matched. Other fixtures covered signed zero, inverted ranges and fixed dice. The random tests check the allowed range.

The Molang suites, both Gson distributions, the TeaVM browser build and the standalone upstream build passed.

Created with GPT-6.3-Astra in Codex.
