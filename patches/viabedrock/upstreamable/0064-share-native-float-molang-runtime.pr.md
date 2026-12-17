# feat(molang): share bounded native float evaluation

## Purpose

Move the interpreter migration, native trigonometry, parser and control-flow bounds into the shared runtime prerequisite. Preserve undefined values, float rounding and return/break behavior for both core and client consumers. Require the preceding Java 25 language baseline and adapt existing custom-entity imports without introducing actor transport.

## Design constraints

Share float arithmetic and native expression behavior across protocol and rendering consumers. Preserve assignment results, scope lifetimes, evaluation order, and unavailable-query semantics.

Hot expression lists get generated hidden classes through `java.lang.classfile`, which needs Java 24 or later and comes from the Java 25 baseline. Generated code reuses the closures' operations and falls back to a closure for any form it does not emit. Set `viabedrock.molang.interpretOnly` to keep only the closures. Variable slot registries are process-wide and bounded, so later names use the map storage.

Prerequisites:

- viabedrock/0000-adopt-java-25-language-baseline.patch: Adopt Java 25 before the float interpreter runtime.

## Validation and remaining limits

Regression coverage includes `BedrockTrigonometryTest`, `MoLangAssignmentResultTest`, `MoLangBytecodeTest`, `MoLangEngineTest`, `MoLangMathTest`. `MoLangBytecodeTest` compares generated classes with the closures over fixed forms and seeded random programs.

Controlled native references cover specific arithmetic, curves, assignments, and query boundaries. They do not establish every Molang expression or rendered actor result.

The [owning patch](0064-share-native-float-molang-runtime.patch) retains implementation rationale and versioned evidence.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0064-share-native-float-molang-runtime.patch#L6-L220)
