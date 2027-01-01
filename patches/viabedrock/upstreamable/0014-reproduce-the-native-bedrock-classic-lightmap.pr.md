# Native classic lighting and vision effects

## Purpose

Use native classic lighting for accepted Bedrock Overworld, Nether and End sessions on direct and ViaProxy routes.
Remove Java's extra low-light vignette and preserve gradual blindness expiry with night vision.
Light vanilla and Sodium terrain like native classic terrain: each smooth vertex keeps the brightest block and sky level around it, each pixel reads the image at level / 15, and north, east and west faces split along native's diagonal.

## Design constraints

Only accepted server metadata or a direct Bedrock connection activates this pipeline.
Keep resource ownership through reload preparation, replacement, and disconnect. Reject stale completions.
Use immutable frame inputs and retire GPU resources with their owning lightmap.

For Overworld air, retain tick-based blindness dimming and attenuate night-vision strength by the same squared visibility.
Cap reciprocal brightness at 255. Preserve alpha, infinite duration, cancellation, and void darkness.
In lava, night vision brightens the fog even with a zero channel and while blindness or darkness is active. Other dimensions, media and the Darkness effect retain their existing paths.

## Validation and remaining limits

REA analysis of the native 1.26.60.5 scalar builders supplies the light-image calculations and their input rules. The commit body lists the addresses.
The End light image uses Java's End flash schedule, because the native schedule is not established.
Private GPU fixtures cover supplied light combinations, gamma, weather, and native float vectors.
Synchronized native 1.26.60.5 Fancy color and distance controls establish 19 expiry steps at noon and midnight.
Native updates remain tick-based. The combined blend creates fractional color values; these do not establish interpolation between ticks.
The verified blend matches every native expiry step within 0.000002, including the gain cap at low brightness.
Blindness alone and the distance curve match the existing Java calculation.
The complete add-on build and its core dependencies pass.
Fresh direct and ViaProxy renderer samples match the native expiry curve within 0.00001 RGBA, including low-brightness gain limits.
The recordings verify cancellation after 20 server ticks and restoration of the pack's ordinary fog range. Both exit normally.

Paired native Fancy frames at noon and midnight cover night vision, blindness and darkness, alone and combined, in air, water, lava with fire resistance and powder snow. 30 fps captures cover the darkness pulse, effect fades and the night vision flicker before expiry.

Paired frames of white concrete under uniform block light, a line light, a point light and a sky light slit establish the terrain sampling rule. The vanilla, Indigo and Sodium terrain paths take the rule; Iris with shaders off uses Sodium's path. Per-pixel sampling and the per-face triangle split bring light gradients and corner-shaded walls within 0.6 RGB rms of native on both renderers. Water surfaces keep Java's light for each face.
The builders' caller-supplied remap flag and brightening term, enhanced lighting, resource-pack lighting overrides, and full sky sampling remain open.
The [owning patch](0014-reproduce-the-native-bedrock-classic-lightmap.patch) retains implementation rationale and versioned evidence.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0014-reproduce-the-native-bedrock-classic-lightmap.patch#L6-L359)
