# Native text shaping

This module applies the Bedrock 1.26.60.5 layout policy to HarfBuzz 14.3.0.
It rounds signed anchors separately and preserves variation-device admission and scaling.
It uses FreeType callbacks from Java.

Use CMake 3.24 or newer, Git and a C++ compiler. From the repository root, run

```sh
cmake -S oreui-native -B build/native -DCMAKE_BUILD_TYPE=Release
cmake --build build/native --config Release
ctest --test-dir build/native -C Release --output-on-failure
cmake --install build/native --config Release --prefix build/resources
```

Pass `-DSTACKANVIL_HARFBUZZ_ARCHIVE=/absolute/path/to/archive.tar.gz` at
configuration time to use a local archive. CMake checks the same SHA-256 digest
for local and downloaded archives. The installation includes the library,
its license and a manifest for the current platform.
