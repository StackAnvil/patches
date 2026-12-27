<!-- full-pr-body -->
Filtering a list with `INT.nullable()` crashed on a null element, although decoding the same list without a filter succeeded. Accumulating a missing optional field with a valid required field also returned a successful result with no record.

Keep nullable values in filtered and keyed collections and when sorting and flattening timeline events. Distinguish a decoded null from a failed read when joining results. Failed required fields still report their original path and prevent construction.

I reproduced the failures in the plain and relocated JSON builds. The new regressions, full test suite and API comparison passed. This change affects the Java codec contract and has no in-game rendering behavior.

Created with GPT-6.3-Astra in Codex.
