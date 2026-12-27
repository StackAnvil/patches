# Featured and creator server browser

Show the live Gatherings catalog with server details, artwork, status, and hosted experience resolution.
Use the existing Bedrock connection path for the advertised transport.

Hosted Xbox JSON-RPC joins read `netherNetId` instead of requiring an IP address and port.
Keep the network ID unchanged when selecting Xbox JSON-RPC signaling.
HTTP NetherNet joins carry the endpoint returned by Gatherings through both signaling and login.
Bedrock 1.26.70.3 takes the login `ServerAddress` from its connection data. ViaBedrock takes it from the Java handshake, so the HTTP path must preserve the real host and port there.
The resolved NetherNet socket address reports the HTTP host and port so Minecraft's connection details do not replace the handshake destination with an origin-address query.
Socket joins retain their advertised port.
Every catalog selection resolves its current destination through Gatherings, including entries with static display addresses.
The captured current Dimension Clash response passes this parser. Regression cases cover both destination types and missing network IDs.
A fresh browser join reaches SoulSteel pack negotiation over Xbox JSON-RPC. The transport then disconnects before StartGame.
This verifies catalog resolution and initial admission. SoulSteel gameplay remains unverified.
The current Mineville response selects HTTP NetherNet.
A live add-on recording through that HTTP destination reaches a visible lobby and completes its scene.
A live add-on join to the Minecraft Snowball Showdown event reaches the event server's menu with the real destination host and capability nonce. Event team selection and gameplay remain unverified.
The browser transport choice has targeted parser coverage. Full native appearance remains unverified.

Keep raw service responses, server endpoints, account data, and captures private.

Server status reads optional metadata from the HTTP NetherNet capability endpoint.
An empty successful response leaves status unavailable and does not prevent joining.
Loopback regression tests cover metadata, empty responses, and invalid player counts.

[Version-specific evidence](https://github.com/StackAnvil/patches/blob/31cd92c0970f0c7c9f622511ed39d9d101e3e6a8/patches/viafabricplus-bedrock/upstreamable/0015-add-featured-server-browser.patch#L6-L57)
