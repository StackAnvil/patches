A server can offer an archive and return it with the Addon type. The
client used to finish parsing that archive and wait indefinitely for
the offer to finish. Acknowledge the transfer and keep the add-on out
of the resource cache. Reject the stack if the server selects the
add-on as a resource.

The regression test mixes an add-on with an ordinary resource pack.
It checks that the session waits for both, then allows a stack that
selects only the resource pack.

A local NetherNet fixture supplied a synthetic archive in 24 chunks
and labeled it Addon. Bedrock 1.26.70.3 and Java 26.4.1 acknowledged
the download and disconnected when the server selected it as a
resource. Both entered gameplay when the server omitted the add-on.
The native details panel reports InitialConnection-58. Java shows the
same failure title and Rabbit help text on its disconnect screen.

The fixture also delayed chunk zero and shortened a middle or final chunk
by one byte. Both clients received all 24 chunks, then showed the
Rabbit error without acknowledging the archive.

A repeated index during the delay left Bedrock waiting for the user
to cancel. Sending the same description again made Bedrock request
indices 24 through 47 for a 24-chunk archive. Java starts a fresh
request window within the declared archive bounds.
