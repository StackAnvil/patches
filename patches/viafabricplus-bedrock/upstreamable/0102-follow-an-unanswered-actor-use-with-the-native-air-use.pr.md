## Purpose

Right-clicking a Bedrock mob with an item now reaches the item's air use when the server offers no interaction, as on the native client.

## Design

ViaBedrock picks Bedrock actors through Java interaction entities. Their local interaction always succeeds, so Java returned before its item use. The add-on now reports its crosshair entity on ViaBedrock's `hovered_actor` channel. When an interaction entity's local success meets an empty server interact text and a held item, Java continues to its own item use. The air use keeps Java's prediction and admission.

## Validation

Paired native 1.26.60.5 and add-on captures against BDS:

- Stone on a still husk and on a cow: native sent `UseItemOnEntity`, then `UseItem` (action Use, face -1). The add-on now does the same.
- Wheat (`action.interact.feed`) and a bucket on a cow: native sent only `UseItemOnEntity` and a swing.
- Empty hand: only `UseItemOnEntity`.

## Limits

The decision uses the interact text that the server sent most recently. A use in the same tick as a new hover still sees the previous text, as on the native client.
