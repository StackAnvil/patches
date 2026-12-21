# Respect material overrides on imported Java faces

Imported texture aliases were copied over the selected material during export. Keep the original alias as the fallback and preserve tint and other authored face properties.

`JavaImportTest` rebinds one face, verifies its sibling and tint, then clears the binding and checks that the original texture returns.

Both the standard and ViaVersion Gson suites passed independently on the upstream base.

Created with GPT-6.3 Astra in Codex.
