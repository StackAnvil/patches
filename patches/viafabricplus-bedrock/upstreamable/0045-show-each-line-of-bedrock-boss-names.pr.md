## Purpose

Draw Bedrock boss bars the way the native client does, on Bedrock connections only:

- Names: Bedrock shows every line of a boss name, and servers use a second line as a subtitle. Java's boss overlay draws one line, so the line breaks appeared as stray glyphs. Multi-line boss names now use Bedrock's layout: one block as wide as its widest line, centered on the bar, lines left-aligned and 10 GUI units apart, with the bar drawn over the lines below the first. Single-line names keep Java's layout.
- Colors: the bar draws Java's untinted white background sprite, then the white progress sprite multiplied by the native tint that ViaBedrock sends. Bars without a tint keep Java's colored sprites.

Java servers keep Java's boss overlay.

## Evidence

- A Bedrock 1.26.60.5 client against a local BDS showed the name layout for withers summoned with multi-line names, including a short first line above a longer second line. Mystrick Games' lobby boss bar ("MystrickGames Lobby", blank line, "New Minigame Conquests!") now matches it on the add-on client.
- Native gray sprite rows equal Java's white bar sprites (background 38/73/57/73/38, progress 74/236/185/140/74). A native 1.26.60.5 client on BDS 1.26.66.1 drew the dragon as (236, 0, 236) and the Wither as (94, 47, 142) over (73, 73, 73).

## Testing

`BedrockBossBarTintsTest` covers snapshot replacement and disconnect. A paired in-game capture should still compare the bar pixels.
