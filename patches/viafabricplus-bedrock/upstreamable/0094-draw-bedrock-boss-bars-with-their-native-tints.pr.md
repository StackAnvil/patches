## Purpose

Draw Bedrock boss bars the way the native client does: Java's untinted white background sprite, then the white progress sprite multiplied by the native tint that ViaBedrock sends. Bars without a tint keep Java's colored sprites.

## Evidence

Native gray sprite rows equal Java's white bar sprites (background 38/73/57/73/38, progress 74/236/185/140/74). A native 1.26.60.5 client on BDS 1.26.66.1 drew the dragon as (236, 0, 236) and the Wither as (94, 47, 142) over (73, 73, 73).

## Testing

`BedrockBossBarTintsTest` covers snapshot replacement and disconnect. A paired in-game capture should compare the bar pixels.
