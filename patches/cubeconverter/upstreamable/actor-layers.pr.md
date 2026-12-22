Evaluate conditional draw layers, partial tint channels, visibility, sampler order and host UV overrides. Expose a snapshot of geometry pivots and common axis lookup for pivot and locator queries.

Tests cover disabled controllers, ordered visibility overrides, inherited alpha and named and numeric axes. Checked [render controllers](https://learn.microsoft.com/en-us/minecraft/creator/documents/animations/animationrendercontroller). REA inspection of Bedrock 1.26.70.3 confirms the lighting and matrix flags in the controller reader. Their defaults remain host policy.

Ran the regression suite with standard Gson and ViaVersion Gson on Java 21 targeting Java 17.
