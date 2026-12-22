The ANTLR parser reports excessive nesting as a syntax error. The Bedrock add-on replaces malformed particle components with zero but rejects expressions that exceed its limits. Keep these cases separate so a recovery handler cannot hide the limit.

The focused parser tests failed before the fix and passed afterward. They cover grouped expressions, calls, conditional branches, unary operators and assignments. The add-on regression is `BedrockParticleEffectTest.keepsExpressionBoundsSeparateFromRecoverableSyntaxErrors`.
