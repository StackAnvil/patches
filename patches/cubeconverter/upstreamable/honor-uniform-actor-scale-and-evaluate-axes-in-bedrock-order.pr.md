<!-- full-pr-body -->
The viewer multiplied a uniform actor scale by every axis and ran unused axis scripts. This could stretch a model or change variables that an animation reads later in the frame.

A supplied `scale` now takes precedence even when it evaluates to one. Otherwise, axes run once each in Z, Y, X order after pre-animation. The decoder prefers lowercase axis keys when a file contains both spellings and still writes camel case.

In Bedrock 1.26.70.3, a counter shared by all three axes produced 321 with both 1.10.0 and 1.26.0 actors. I checked the field spellings with REA and compared render markers with the browser viewer. All 438 visible scale checks agreed. I excluded 42 hidden markers. The regression tests cover conflicting keys, a changing uniform scale, skipped assignments and a track reading the counter.

Both Gson distributions, the demo tests, the API compatibility check and the browser suite passed.

Created with GPT-6.3-Astra in Codex.
