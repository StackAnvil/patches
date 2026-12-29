Reserve dry and waterlogged block states before a server supplies its pack. Each default carrier has an empty model so the client can load its blockstate definition on startup.

Mob Maze used 18,604 states and requested another 10,341. The default pool provides 32,768 dry states. `BedrockCarrierSelectorsTest` checks capacity and selector order. The reservation increases the size of the client registry and stays fixed for the session.
