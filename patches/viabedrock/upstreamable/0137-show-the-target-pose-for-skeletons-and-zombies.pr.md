## Purpose

Show when a skeleton, zombie, or melee piglin has a target. Keep the bow drawn until the skeleton finishes charging. Leave drowned and crossbow piglins on their own animation paths.

## Verification

A local protocol 2259 server gave a sword piglin, a brute, a ranged piglin, and a pillager the same target. In Java, the first two raised their weapons while the other two loaded their crossbows. The melee weapons lowered when the target cleared.

The local tests cover target changes, bow charge, piglin weapon changes, item admiration, and preservation of the NoAI flag.
