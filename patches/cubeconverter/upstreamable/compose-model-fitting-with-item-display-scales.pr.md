<!-- full-pr-body -->
A 96-unit-wide item with an auto-fitted GUI transform covered 96 units in the 16-unit slot. Applying the model scale also replaced handwritten values on all three axes, even when the factor was one.

Compose the scales per axis and preserve the GUI fit. Moving or rotating a fitted icon keeps its size. The exporter checks only the fitted scale when deciding whether to apply automatic compensation. Correct the vertical offset from scaling Bedrock coordinates around the base of an item before applying Java's display transform around its center. The raw export remains available to hosts that handle the fit themselves.

The hotbar fixture uses the same nine inputs in a stock Java client at GUI scale two. On the pinned base, one icon matched its control. With this patch alone, all nine matched the controls in width, height and vertical center.

| Before | After |
| --- | --- |
| ![Nine Java hotbar slots with oversized or shifted pink item models](https://github.com/user-attachments/assets/a87b9b73-e002-460e-8b40-1eaddcad1946) | ![The same hotbar with each model centered at its authored or fitted size](https://github.com/user-attachments/assets/4463cc4d-fece-42c2-ae48-19c0f204d231) |

Regression tests cover identity, signed scales, auto-fit and rotated offsets. The regular and relocated Gson suites, API comparison and 34 browser tests passed.

Created with GPT-6.3-Astra in Codex.
