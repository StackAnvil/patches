<!-- full-pr-body -->
Render conditions such as `math.sqrt(-1) == 0` took the wrong branch. Keep non-finite results inside an expression and convert them to zero on assignment. Bedrock 1.26.70.3 does this for actor and temporary variables in initialization, pre-animation and controller entry scripts. BDS 1.26.71.1 retains those errors across stores, so I followed the client.

Bedrock also combines multipliers and offsets before applying them to a runtime value. For example, `v.x + 16777216 - 16777216` preserves `v.x`. REA showed why an identity operation can even preserve a string. A dynamic number divided by a constant instead uses a rounded reciprocal.

Round float operations and incoming timestamps in the TeaVM viewer so the controller curves, transforms and scripts agree. The tests cover call order, live bindings, signed zero, dice bounds, domain errors and precision.

I checked 559 trigonometry comparisons in the server and browser. With the operator-order change in #110, 832 further server results and 336 in-game actor markers matched. The Molang suites, both Gson distributions, the standalone upstream build and its 32 browser tests passed.

Created with GPT-6.3-Astra in Codex.
