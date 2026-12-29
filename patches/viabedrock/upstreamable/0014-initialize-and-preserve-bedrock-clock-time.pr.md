<!-- full-pr-body -->
Bedrock servers can send `SyncWorldClocks` during configuration and play. ViaBedrock only translates `SetTime` and drops whole days from the tick count. A lobby set to dusk can also drift into night if the server disables daylight cycling after sending the time.

Translate both packets to Java’s `Set Time`. Keep the latest clock values through join, match clocks by registry name, and preserve the full tick count. The Overworld stays paused while either the server clock is paused or daylight cycling is disabled. Resuming skips the time spent paused.

I built this patch on its own and ran the clock tests in StackAnvil. They cover join timing, repeated updates, pause and resume, and the values sent to Java. One case reproduces what BDS 1.26.60.6 sends at dusk with daylight cycling disabled. The Overworld reports tick 13000 and `IsPaused=false`, but the Bedrock client keeps the sky fixed.

Created with GPT-6.3 Astra in Codex.
