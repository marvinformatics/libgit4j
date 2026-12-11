---
type: decision
title: Combine two try-with-resources in a row into one
updated: 2026-12-11
sources:
  - owner 2026-12-10T21:31
  - https://github.com/marvinformatics/libgit4j/pull/15
---

# Combine two try-with-resources in a row into one

## Order

2026-12-10T21:31: "Please make sure to combine 2 subsequent try with resources
into one". The owner confirmed it covers both nested and back-to-back pairs.

## How it is applied

The rule and its exceptions are in the root AGENTS.md (Code style and Code
review), added in #15.
