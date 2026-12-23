<!-- full-pr-body -->
Adding controller events changed the constructor signature used by applications compiled against 2.0.1. Restore the seven-argument constructor and give those states the same empty event lists as decoded states without effects.

I reproduced the incompatibility with japicmp against the four published 2.0.1 JARs. All four source and binary compatibility checks now pass, along with the upstream build and a regression test for programmatically constructed states.

Created with GPT-6.3 Astra in Codex.
