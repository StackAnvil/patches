## Suggested verification

Trigger an actor event with both audio and particles. Check that each effect follows the actor and plays once.

Hit a glow squid and an ordinary squid in dim water. Check that the glow squid goes dark and brightens again after five seconds. Hit it twice within five seconds to check that the second burst restarts the timer.

## Local regression coverage

`ActorEventEffectsTest` checks local and remote recipients and the separate curse sound request. A protocol 2259 fixture on Java 26.4.1 showed an apparition for each local guardian event. The mining fatigue effect alone showed none. Audio playback and native timing still need comparison.

On a local protocol 2259 server, attacks from a player produced both hurt and ink events. Damage without an attacker produced only hurt. The official 1.26.70.3 client and Java 26.4.1 both dimmed only the glow squid that released ink. Java counts the interval in game ticks, so changing the tick rate can change its duration.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viabedrock/upstreamable/0149-reproduce-native-actor-event-particles-and-sounds.patch#L7-L102)
