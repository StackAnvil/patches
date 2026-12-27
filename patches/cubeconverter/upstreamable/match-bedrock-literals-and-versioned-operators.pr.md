<!-- full-pr-body -->
The parser accepted invalid query calls, missing or surplus math arguments and arithmetic on values that Bedrock knows are nonnumeric. A script could then run and change variables even though the client rejected it.

Validate these expressions before compilation. Use [the source version](https://github.com/Mojang/bedrock-samples/blob/v1.26.70.3/documentation/Molang.html) for the 1.17.40 checks on string literals and grouping. Values read through variables stay dynamic. The host can still supply its own bindings.

I traced numeric operand checks with REA on Bedrock 1.26.70.3 and ran actor scripts in the client. BDS 1.26.71.1 confirmed the version boundary using controller diagnostics and entity tags. The tests cover valid alternatives and check that invalid scripts leave variables unchanged.

Both Gson distributions, the Molang and browser tests and the standalone build passed. I also compiled the script groups for all 222 actors and attachables in the installed packs.

Created with GPT-6.3-Astra in Codex.
