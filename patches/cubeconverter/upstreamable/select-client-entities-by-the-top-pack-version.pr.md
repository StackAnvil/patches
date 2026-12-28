<!-- full-pr-body -->
An older pack on top could show a newer entity, hide the matching file at the same path, or supply textures from another version. Resolve the highest compatible client entity across the stack using the [top pack's declared minimum](https://learn.microsoft.com/en-gb/minecraft/creator/reference/content/versiondisambiguation?view=minecraft-bedrock-stable). Merge only definitions at the winning version.

I checked the actor reader and version comparison with REA. In four two-pack runs on Bedrock 1.26.70.3, both Java loaders and the compiled browser resolver matched all 768 markers. Those runs varied the top manifest, file paths, missing fields, short versions, prereleases and malformed versions. In 48 more comparisons, a prerelease or build suffix required all three version numbers.

Both JSON builds, API checks and browser tests passed. The existing unversioned host fragments keep their layer rules. Geometry and attachables keep the client version.

Created with GPT-6.3-Astra in Codex.
