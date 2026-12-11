---
type: decision
title: Bind every libgit2 symbol and wrap every capability
updated: 2026-12-11
sources:
  - owner 2026-12-10T11:00
  - owner 2026-12-11T15:32
  - owner dialog 2026-12-11 on SSH
  - https://github.com/marvinformatics/libgit4j/pull/21
  - https://github.com/marvinformatics/libgit4j/pull/23
---

# Bind every libgit2 symbol and wrap every capability

## Orders

- 2026-12-10T11:00: "make sure the Per-OS bindings are tested for new
  additions... so if libgit2 introduces a new function a unit test will break
  the new code has no binding"
- 2026-12-11T15:32: "libgit4j must be feature complete, covering what libgit2
  offers."
- Dialog, 2026-12-11, asked whether to add SSH: "ow fuck me. libgit4j-libgit2
  should expose everything libgit2, everything, on every new libgit2 agent must
  review and add any missing methods. Save that on AGENTS.md"

## How it is applied

- `BindingsCoverageTest` fails until every header symbol is in
  `libgit2/src/jextract/includes.txt` or `not-bound.txt` (#2).
- `not-bound.txt` holds only three kinds of symbol; on every libgit2 bump an
  agent reviews the headers and binds what is missing (#21). The rules are in
  the root AGENTS.md, Modules.
- `ApiCoverageTest` fails unless every bound function is called by the api or
  listed in `api/src/test/resources/not-wrapped.txt` with a reason (#23). The
  list shrinks with every API PR and measures what is left; the
  [master plan](../plan/master-plan.md) groups it by area.

## Replaced

The first API covered only what a clone-and-checkout caller needs.

Related: [the libgit2 module](../concepts/libgit2-module.md),
[one big release](one-big-release.md).
