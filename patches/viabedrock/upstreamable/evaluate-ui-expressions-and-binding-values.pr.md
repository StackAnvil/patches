## Suggested verification

Evaluate a binding with an absent value and an explicit null. Check how each affects the expression result.

The 1.26.70.3 actionbar fixture removed the first four bytes of `!js.5.80000114440918` and compared the remainder with 5. The comparison for equality passed. The greater-than comparison passed only after the input changed to `!js.6.1`.

## Local regression coverage

`UiBindingValuesTest` and `UiExpressionTest` exercise value lookup, token recovery and the operators shared with CubeConverter.
