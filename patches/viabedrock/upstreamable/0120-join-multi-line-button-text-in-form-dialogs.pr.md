Bedrock forms keep their line breaks and send numbers the way native clients write them. Java dialogs and the forms library differ in three places:

- Buttons: Bedrock renders every line of a button, and servers use a second line for subtitles such as player counts. Java dialog buttons draw one line, so a raw `\n` showed as a stray glyph. Form dialog buttons, and the header and label rows that dialogs show as buttons, now join their lines with one space.
- Body text: each line used to become its own plain message, and Java pads plain messages like paragraphs. A single break inside a sentence got a paragraph gap. Body text now stays in one plain message, and Java breaks its lines at each newline.
- Slider responses: mcstructs-bedrock serializes the slider value as a Java float, so a whole value was sent as `6.0`. Native clients write `6`, and a server that compares the raw response or parses the slider as an integer can reject the translated value. Whole slider values are now written as integers. Fractional values such as `0.5` are unchanged.

## Evidence

- NetherGames' server selector sends buttons such as `BonfireMC\n§21 playing`. Minehut's age prompt label breaks inside a sentence; on a Java 26.3 client it now reads as consecutive lines.
- Native 1.26.60.5 submitted a `ModalFormData` with toggles, a slider, a dropdown and a text field to BDS 1.26.60.6 as `[null,null,null,true,false,6,0,"Alex"]`.

## Validation

- `FormDialogTextTest` feeds an action form with `\n` and `\r\n\n` button breaks, and a custom form label with single and double breaks, through the form request handler and checks the resulting dialog.
- `SliderFormResponseTest` checks the response for a whole slider value, a fractional slider value and a label.
