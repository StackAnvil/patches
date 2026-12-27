<!-- full-pr-body -->
Older controllers could choose the wrong state when a divisor was negative or a condition mixed comparisons. Decimal thresholds also changed when Java rounded the entire literal at once.

This preserves the [versioned Molang behavior](https://github.com/Mojang/bedrock-samples/blob/v1.26.70.3/documentation/Molang.html) in the interpreter and both compilers. Hosts can pass the pack and controller versions to `Rules.forAnimationController`. Existing callers keep modern defaults.

I checked the literal parser with REA on Bedrock 1.26.70.3. On BDS 1.26.71.1 I ran entity animation controllers and read the selected states from entity tags. The 500 mixed-operator results across four source versions matched. I also checked that `3 * 1 / 7` rounds as `3 * (1 / 7)` on the client and server, for both literal and variable inputs. Separate probes covered the division cutoff, the controller version switch and decimal rounding.

The Molang suites and both Gson distributions passed. I also built the patch alone on the upstream base.

Created with GPT-6.3-Astra in Codex.
