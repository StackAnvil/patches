Resolve actor material inheritance, shader flags and ordered bone assignments independently of a rendering backend. Collect reachable geometry and texture pairs without dropping combinations selected by independent or random queries.

The regression tests cover inheritance cycles, replacement, wildcard precedence, duplicate aliases and correlated versus independent selectors. See [material inheritance](https://wiki.bedrock.dev/concepts/shaders) and [render controller arrays](https://learn.microsoft.com/en-us/minecraft/creator/documents/animations/animationrendercontroller).

Ran the regression suite with standard Gson and ViaVersion Gson on Java 21 targeting Java 17.
