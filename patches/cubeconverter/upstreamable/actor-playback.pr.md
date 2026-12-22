Resolve reachable aliases and reject cyclic controller dependencies before creating players. Drive one persistent player per controller reference. Support versioned first entry, forced selection, nested restarts, transition scripts and pose crossfades. Deliver entry effects after child sampling. The host supplies compiled conditions, clip sampling, pose composition and effect delivery.

Tests cover nested selection, first-frame timing, command precedence, blending, muted playback and effect order. Checked [animation controllers](https://learn.microsoft.com/en-us/minecraft/creator/documents/animations/animationcontroller). The version threshold preserves existing client behavior. Native timing has not been independently established.

Ran the regression suite with standard Gson and ViaVersion Gson on Java 21 targeting Java 17.
