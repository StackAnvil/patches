Minehut switches Overworld to End and back within 28 milliseconds in the private recording. An old queued tracker tick can send 16-section data after the active dimension expects 24 sections. Reject stale tick and light callbacks by tracker identity.

The same per-tracker slot now continues a tick that ends at its 30 ms budget with ready chunks still queued. The next slice runs after the event loop's next I/O step instead of the next 100 ms timer tick. On a local BDS this cut the time for the Java client to hold 99% of the view after a teleport from 5.7 to 7.2 s down to 2.3 to 3.5 s.

Validation: the full ViaBedrock suite passes; the saved scene is the integration regression. No server-specific condition is used.
