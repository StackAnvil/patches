<!-- full-pr-body -->
Scripts that measure a bone before animation were reading zero. Resolve origins, rest rotations and local bounds against the queryable geometry. Read the last complete parented pose for the orientation matrix and TRS, including the pivot and excluding actor scale. Seeking and changing actors discard the previous pose.

I checked the query registrations with REA and tested marker bones in Bedrock 1.26.70.3. The comparisons covered inherited transforms, inflation, missing bones, collapsed axes and rotations on either side of 90 degrees. With the browser precision changes in #111, all 522 visible predicates matched the client. I excluded 30 obscured markers. The base Molang runtime still normalizes undefined angles to zero until #111.

The standalone upstream build and all 29 viewer tests passed. New JVM tests cover model lookup, bounds, pose lifetime and transform values.

Created with GPT-6.3-Astra in Codex.
