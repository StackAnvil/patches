A platform can supply a world point for assisted interaction. The input
writer uses the player's current position to calculate pitch and yaw.
When the platform releases the point, the writer resumes sending the
last rendered camera rotation.

A regression test moves the player toward a fixed floor target and
then clears the target. On a local NetherNet server, Bedrock 1.26.70.3
and Java 26.4.1 sent assisted pitches within 0.00001 degrees of each
other after selection settled. The visible pitch stayed near eight
degrees. The first matching frame varied between clients.
