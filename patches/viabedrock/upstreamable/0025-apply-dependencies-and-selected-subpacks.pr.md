Apply resource pack dependencies and the server-selected subpack before conversion. Cache converted packs by their effective content so subpack variants cannot share stale output.

Missing textures must return no image before lookup reaches the subpack view. CubeCraft exposes this case when an upper pack omits a texture supplied by another pack. Without the fallback, pack conversion throws before world join.

This depends on [CubeConverter #109](https://github.com/AlexProgrammerDE/CubeConverter/pull/109). ViaBedrock opens the archive and handles unknown server selections. CubeConverter resolves the root, overlays the selected folder and keeps edits separate from the input.

The resource pack tests and Checkstyle passed with the bundled UI and images. A generated client `.mcpack` fixture verified that exporting one edited variant preserves its sibling and leaves the input unchanged.
