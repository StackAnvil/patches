<!-- full-pr-body -->
Scripts that measure a bone before animation were reading zero. Resolve origins, rest rotations and local bounds against the queryable geometry. Read the last complete parented pose for the orientation matrix and TRS, including the pivot and excluding actor scale. Seeking and changing actors discard the previous pose.

Locator queries subtract the owning bone's rest pivot. An attachment can use the wearer's model for the root lookup. The coordinate lookups use exact names and axes. #120 handles older scripts that fold case at load time.

I checked the registrations and locator callbacks with REA and tested marker bones in Bedrock 1.26.70.3. On the combined stack, 522 bone and 388 additional locator, script-case and initialization comparisons matched the client. I excluded 30 obscured markers and 20 direct field-access expressions that produced no usable client value. I also compared 48 scalar conditions on stored query results. Matrices and vectors both test false. The base Molang runtime normalizes undefined angles to zero until #111.

The standalone build and all 29 viewer tests passed. New JVM tests cover model lookup, bounds, pose lifetime, initialization and root versus local offsets.

Created with GPT-6.3-Astra in Codex.
