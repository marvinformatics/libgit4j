---
type: decision
title: No java.io.File; Path and java.nio.file everywhere
updated: 2026-12-11
sources:
  - owner 2026-12-11T16:45
  - https://github.com/marvinformatics/libgit4j/pull/24
  - https://github.com/marvinformatics/libgit4j/pull/22
---

# No java.io.File; Path and java.nio.file everywhere

## Order

2026-12-11T16:45: "ow, BTW, no java.io.File. I want all using Path and nio
apis", then "that a hard rule that should go to agents.md".

## How it is applied

- No `java.io.File`, `File.separator`, `File.pathSeparator`, `.toFile()` or
  `deleteOnExit`. The only exception is a JDK API that takes nothing but a
  `File`, such as `ProcessBuilder.directory`, converted at the call site.
- Reviewers treat any other use as must-fix.
- PR #24 adds the rule to AGENTS.md and fixes api and tests; the `libgit2/`
  fix (`NativeLibrary`'s temp copy) rides in #22. #24 is merged; #22 is
  open.
