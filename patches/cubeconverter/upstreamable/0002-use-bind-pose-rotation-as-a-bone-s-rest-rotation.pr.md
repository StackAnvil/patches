## Purpose

Older Bedrock geometry (format 1.8.0) can store a bone's rest orientation only in `bind_pose_rotation`. `BedrockGeometryParser` read only `rotation`, so those bones lost their rest orientation. The vanilla `villager_v2` and `zombie_villager` brims (`bind_pose_rotation` `[-90, 0, 0]`) stood upright in front of the face instead of lying flat as a hat brim.

## Change

Fall back to `bind_pose_rotation` when a bone has no explicit `rotation`. When both fields exist, as in the vanilla cape and pufferfish spines, `rotation` keeps precedence because both fields hold the same value in those models.

Native animations place this orientation beneath their channels and exclude it from `this`: the v1.8 cow body sets `bind_pose_rotation` `[90, 0, 0]` and its setup animation resets the body with `-this`, while the v1.0 body without a bind pose uses `90 - this`. Both lie flat only under that reading.

## Validation

- `BedrockGeometryBindPoseTest.legacyBindPoseRotationLaysTheVillagerBrimFlat` covers the reduced `geometry.villager_v2` head and brim.
- `BedrockGeometryBindPoseTest.explicitRotationTakesPrecedenceOverTheBindPose` keeps `rotation` ahead of `bind_pose_rotation`.
