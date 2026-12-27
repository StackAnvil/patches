<!-- full-pr-body -->
CubeConverter dropped the attack cooldown and start sound from Mojang's [iron spear](https://github.com/Mojang/bedrock-samples/blob/v1.26.70.3/behavior_pack/items/iron_spear.json). The item codecs now retain those settings, including the use trigger, and validate movement, duration and event names against the file format.

The [released schemas](https://github.com/Mojang/bedrock-samples/tree/v1.26.70.3/metadata/json_schemas/server/item) and Bedrock 1.26.70.3's schema registrations agree on `if_first` and `always`. The dedicated server rejects `on_attack` for `start_using`. Before 1.26.50, `start_sound` must name a [level sound event](https://github.com/Mojang/bedrock-samples/blob/v1.26.70.3/metadata/json_schemas/server/common/1.20.50/LevelSoundEvent.json). Later formats accept custom sound names.

The existing constructors still work. Java record patterns for `Cooldown` need an extra `type` component. Patterns for `UseModifiers` need `startUsing` and `startSound`.

I compared 2,625 item definitions with the 1.26.71.1 dedicated server's parser diagnostics. All decisions agreed. All 82 sample items loaded, including the seven spears. Both JSON builds, API checks and the standalone build passed. These checks cover resource decoding. They do not measure gameplay timing or sound playback.

Created with GPT-6.3-Astra in Codex.
