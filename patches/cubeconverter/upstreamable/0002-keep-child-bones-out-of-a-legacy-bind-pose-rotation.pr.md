## Validation and scope

- Verified against native Bedrock 1.26.60.5, which draws `geometry.llama.v1.8` legs hanging downward while keeping the body's `bind_pose_rotation` `[90, 0, 0]`.
- Includes the `BedrockGeometryBindPoseTest` JUnit regressions covering `geometry.llama.v1.8` (`legacyBindPoseRotationLeavesChildBonesUpright`), hat brim cube pivot/rotation application, and explicit bone `rotation` precedence (`explicitRotationTakesPrecedenceOverTheBindPose`).
- Remaining scope: applies only to legacy bones without an explicit `rotation` and cubes without their own `rotation`.
