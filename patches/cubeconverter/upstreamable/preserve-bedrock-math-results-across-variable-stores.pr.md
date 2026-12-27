<!-- full-pr-body -->
A render controller evaluating `math.sqrt(-1) == 0` took the wrong branch. Keep non-finite results inside an expression and convert them to zero on assignment. Also match Bedrock’s float angle conversions, runtime operand rules and dice bounds.

I checked the assignment boundary with a two-texture actor fixture in Bedrock 1.26.70.3. Initialization, pre-animation and animation controller entry scripts all read back zero for stored domain errors. This held for both actor and temporary variables. BDS 1.26.71.1 retains those errors across assignment, so the client determines the behavior here.

I compared the standalone patch with 559 trigonometry checks in BDS animation controllers. All matched. Other fixtures covered signed zero, inverted ranges and fixed dice. The random tests check the allowed range.

The browser was also making different comparisons because TeaVM kept double precision through intermediate calculations. Round intermediate float operations and narrow JavaScript inputs before computing frame deltas. A remapped controller variable and the equivalent script expression now compare equal. A rotated bone has the same matrix on both runtimes, and all 559 angle checks also pass in the browser.

The Molang suites, both Gson distributions, the standalone upstream build and all 32 browser tests passed.

Created with GPT-6.3-Astra in Codex.
