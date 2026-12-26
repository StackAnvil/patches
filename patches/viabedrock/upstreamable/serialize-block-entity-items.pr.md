Shelves display dyed armor as brown even when #536 gives the item the correct color. Shelves and campfires both read the legacy item tag, which is always empty on a Java structured item.

Use ViaVersion’s item codec to write the stack and its components. Resolve registry entries such as enchantments in the same order ViaBedrock sends them to the client.

I built this change independently and tested the shelf case in game with stock ViaFabricPlus and its Bedrock add-on on a local Bedrock test server. Both screenshots include #536. Only the second includes this fix. The helmet on the far right is undyed.

| Before | After |
| --- | --- |
| ![All nine leather pieces appear brown](https://github.com/user-attachments/assets/3f067dcd-0bdb-4976-b474-aa318ce95643) | ![Eight dyed pieces show their colors and the undyed helmet remains brown](https://github.com/user-attachments/assets/231b7ba7-216f-447c-bc1f-fbac39f7e7eb) |

Created with GPT-6.3 Astra in Codex.
