<!-- full-pr-body -->
Crack particles can disappear when another player punches a block. InPVP sent `0x050033E2` and `0x010033E2` for two faces of the same block. Looking up the entire value produced “Missing block state” warnings.

Try the full ID first to preserve 32-bit hashed IDs. If that lookup fails, strip the face from the high byte and retry.

Built independently against upstream. A local test covers face-encoded, plain, hashed and unknown IDs. An earlier live InPVP check found no missing block state warnings for punched blocks after this change.
