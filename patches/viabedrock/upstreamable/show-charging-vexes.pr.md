<!-- full-pr-body -->
Vexes now raise their swords and switch textures only while charging. Bedrock’s render controller and attack animation use `query.is_charging`. In a protocol 2259 recording, the `CHARGING` flag changed repeatedly while the target stayed the same.

Built independently against upstream. A local metadata test checks that the Java charging flag clears between attacks even when the vex keeps moving.
