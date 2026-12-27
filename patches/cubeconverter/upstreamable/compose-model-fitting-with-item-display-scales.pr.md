<!-- full-pr-body -->
A 96-unit-wide item with an auto-fitted GUI transform covered 96 units in the 16-unit slot. Applying the model scale also replaced handwritten values on all three axes, even when the factor was one.

Compose the scales per axis and preserve the GUI fit. Correct the vertical offset from scaling Bedrock coordinates around the base of an item before applying Java's display transform around its center. The raw export remains available to hosts that handle the fit themselves.

I compared nine hotbar icons on a stock Java client against hand-sized controls. The first fix restored their sizes and exposed an eight-pixel shift at GUI scale two. A regression now covers that offset and a rotated transform. The regular and relocated Gson suites, API comparison and 34 browser tests passed.

Created with GPT-6.3-Astra in Codex.
