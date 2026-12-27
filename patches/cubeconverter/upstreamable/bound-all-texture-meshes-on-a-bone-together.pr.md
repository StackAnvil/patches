<!-- full-pr-body -->
A bone with several texture meshes could return many times the requested number of cubes. Missing sprites bypassed the limit entirely, and directly expanding a hidden bone still returned geometry.

Share one allowance across the bone. Each generated voxel and each fallback cutout uses one slot. Authored cubes remain untouched and invisible sprites can still fit once the allowance is exhausted.

I reproduced all three failures with both JSON backends. The regression tests, API comparison and standalone build passed. I also checked two meshes on one bone in Bedrock 1.26.70.3 and confirmed the alpha 1 to 2 extrusion boundary with an opaque material. The output limit itself is a caller setting.

Created with GPT-6.3-Astra in Codex.
