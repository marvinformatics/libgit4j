---
type: decision
title: Bind every libgit2 symbol at all times, and track what the API wraps
updated: 2026-12-11
sources:
  - owner 2026-12-10T11:00
  - owner 2026-12-11T15:32
  - owner dialog 2026-12-11 on SSH
  - owner dialog 2026-12-11 on the feature-complete yardstick
  - owner dialog 2026-12-11 on which order wins
  - https://github.com/marvinformatics/libgit4j/pull/21
  - https://github.com/marvinformatics/libgit4j/pull/23
  - https://github.com/marvinformatics/libgit4j/pull/22
---

# Bind every libgit2 symbol at all times, and track what the API wraps

## Orders

- 2026-12-10T11:00: "make sure the Per-OS bindings are tested for new
  additions... so if libgit2 introduces a new function a unit test will break
  the new code has no binding"
- Dialog, 2026-12-11, asked whether to add SSH: "ow fuck me. libgit4j-libgit2
  should expose everything libgit2, everything, on every new libgit2 agent must
  review and add any missing methods. Save that on AGENTS.md"
- Dialog, 2026-12-11, on the feature-complete yardstick: "for libgit2
  bindings, expose the kitchen sink. I don't want a new release of
  `libgit4j-libgit2 2.0.0-rc.1-X` to expose a function that could have been
  exposed yesterday."

- Dialog, 2026-12-11: "`libgit4j-libgit2 2.0.0-rc.1-3` must expose
  everything libgit2 offers. libgit4j for now, is good enough with jgit
  feature parity"

## Decision

- libgit4j-libgit2 exposes everything libgit2 offers and binds every exported
  symbol at all times. `2.0.0-rc.1-3` (#22, which also builds SSH) is meant to
  be the first release that does. A release must never add a symbol that an earlier one could already
  have bound; only a new libgit2 version brings new symbols.
- The API's current bar is JGit parity, and wrapping the rest is the
  longer-term direction; see [feature complete](feature-complete.md).

## Gap found

The rule was not met on `main`, as a check of the library's export table
found (not an owner input). The built library exports 989 `git_` functions,
and 111 are neither bound nor listed. They live in `git2/sys/*.h` headers that
jextract and `BindingsCoverageTest` never scanned. #22 is extended to bind all
of them and to test against the real export table. `2.0.0-rc.1-3` is meant
to be the first release that truly binds everything.

## How it is applied

- `BindingsCoverageTest` fails until every header symbol is in
  `libgit2/src/jextract/includes.txt` or `not-bound.txt` (#2).
- `not-bound.txt` holds only three kinds of symbol; on every libgit2 bump an
  agent reviews the headers and binds what is missing (#21). The rules are in
  the root AGENTS.md, Modules.
- `ApiCoverageTest` fails unless every bound function is called by the api or
  listed in `api/src/test/resources/not-wrapped.txt` with a reason (#23). The
  [master plan](../plan/master-plan.md) groups that list by area.

Related: [the libgit2 module](../concepts/libgit2-module.md),
[one big release](one-big-release.md).
