<!-- full-pr-body -->
ViaBedrock reads the Overworld cloud settings from `DimensionData` and discards them. Java then shows clouds at its default height even when the server disables them.

Keep the cloud height and visibility flag alongside the dimension bounds. Set Java's cloud height and use a transparent cloud color when clouds are disabled. When clouds are enabled, keep the registry's existing color. Other environment attributes stay intact.

`GameSessionStorage` now exposes a `DimensionDefinition` instead of an integer pair. It stores the minimum Y and height range, with a `maximumY()` accessor for the upper bound.

## Verification

- Built this change on its own against the pinned ViaBedrock base.
- Ran the local dimension packet and registry tests. They cover signed cloud heights, both visibility settings, the next packet field, missing attributes and preservation of an existing fog color.

These checks cover the packet and registry data. I did not verify rendering in a running client.
