<!-- full-pr-body -->
Mixed comparisons treated all strings as distinct from numbers. A string variable used by arithmetic always read as zero. Bedrock reads the low 32 bits of the stored name as a float, and the empty string compares equal to zero.

REA showed why comparison order matters. The second runtime value selects a float or a full name comparison. A constant can supply that choice directly. I used the same rules in both compilers and the interpreter.

I checked 48 comparisons over 16 strings, including non-ASCII and empty values, in Bedrock 1.26.70.3, the dedicated server and the browser build. Both JVM engines, the API comparison, the standalone build and all 29 viewer tests passed. Folding arithmetic such as `v.name + 0` is separate.

Created with GPT-6.3-Astra in Codex.
