<!-- full-pr-body -->
Attach independent geometry with namespaced bones while preserving source models and checking texture compatibility.

Layer 8 of 8 targets `feat/resource-library`.

Built on Java 17 with both standard Gson and ViaVersion Gson. Tested detached copies, collisions, cycles and the vanilla pillager arm casing mismatch. Composed all 847 CubeCraft models and 242 of 244 vanilla models with prefixed copies, including inherited geometry from models/mobs.json. Block export rejected the self-parenting body in geometry.pufferfish.mid and the duplicate hat in geometry.zombie.villager.v1.8.

Created with GPT-6.3 Astra in Codex.
