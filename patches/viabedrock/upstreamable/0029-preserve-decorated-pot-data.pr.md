## What changes

Java now shows the same sherds on the item and the placed pot. A plain or missing side leaves the other patterns in place. The block entity also keeps the stored item and loot data.

## Verification

A protocol 2259 replay sent Java 26.4.1 a plain pot and a pot with three different sherds. Before the change, both icons and tooltips showed plain pots. After the change, the decorated icon showed patterns and its tooltip listed Heart, Archer and Angler. The plain pot stayed the same.

`DecoratedPotBlockEntityRewriterTest` and `ItemDataRewriterTest` cover side order, partial lists, unknown items and extra entries. To check a placed pot in game, use four different decorations, reload the chunk and compare each face and the stored item.
