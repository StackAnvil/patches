<!-- full-pr-body -->
A host could decode a particle timeline but had to read emitter travel events itself. That made it easy to fire an event too early at an exact boundary or to dispatch distances in string order.

The new component accessors keep emitter and particle triggers separate. The host supplies cumulative distance before and after each update. Fixed thresholds fire before repeating intervals. Each interval fires at most once per update.

I checked the [emitter component](https://learn.microsoft.com/en-us/minecraft/creator/reference/content/particlesreference/examples/particlecomponents/emitter_lifetime_events_proxy?view=minecraft-bedrock-stable) and traced the reader and callbacks in Bedrock 1.26.70.3 with REA. In game, a two-block move triggered a repeat at two blocks and left the one-shot at two blocks pending. I replayed the same event definitions with eleven equal movement steps. All 502 readable markers matched across 21 groups. Two were hidden. The replay checks event ordering and boundaries. It does not measure Bedrock’s frame timing.

I also loaded all 227 particle definitions in the installed packs, including 214 compiled files. Both Gson test suites and all 34 isolated browser tests passed.

Created with GPT-6.3-Astra in Codex.
