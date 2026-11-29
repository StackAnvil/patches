Chiseled bookshelf contents arrive on Java in the wrong slots, or are rejected entirely. Bedrock saves all six slots of a chiseled bookshelf in order and writes `Slot: 0` into every entry, with an air item for an empty slot. The rewriter copied each entry's `Slot`, so every book went to slot 0, and the air entries made Java reject the block entity:

```
Failed to decode value '{Slot:0b,count:1,id:"minecraft:air"}' from field 'Items' at index 0': Item must not be minecraft:air
```

Now the list position is the slot, and entries the item rewriter returns as empty are omitted.

Validation: a unit test converts a six-entry shelf with books in slots 0 and 4. The Hive's Murder Mystery maps produced the errors above on every chunk with a bookshelf.
