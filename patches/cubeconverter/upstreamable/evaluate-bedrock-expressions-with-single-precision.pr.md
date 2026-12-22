## Purpose

The Java 17 `molang` module contains the MochaFloats 6.1.0 sources and the bounded Bedrock evaluator. It preserves the MIT notices and sine table credits.

Add `molang-modern` at runtime on Java 25 to compile frequently used expressions. The evaluator discovers the compiler through `ServiceLoader`. Without it, the evaluator keeps the Java 17 closures. Set `-Dviabedrock.molang.interpretOnly=true` to disable compilation.

## Verification

Run `./gradlew :molang:test :molang-modern:test`. The tests compare the interpreter, closures and generated classes. They also check that repeated evaluation loads the compiler and preserves the result.

The native comparison tests require separate fixtures. The default tests do not establish parity for every expression.
