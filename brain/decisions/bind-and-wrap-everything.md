---
type: decision
title: Bind every libgit2 symbol at all times, and track what the API wraps
updated: 2026-12-21
sources:
  - owner 2026-12-10T11:00
  - owner 2026-12-11T15:32
  - owner dialog 2026-12-11 on SSH
  - owner dialog 2026-12-11 on the feature-complete yardstick
  - owner dialog 2026-12-11 on which order wins
  - https://github.com/marvinformatics/libgit4j/pull/21
  - https://github.com/marvinformatics/libgit4j/pull/23
  - https://github.com/marvinformatics/libgit4j/pull/22
  - https://github.com/marvinformatics/libgit4j/pull/196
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
  symbol at all times. `2.0.0-rc.1-3` (#22, which also builds SSH) is the
  first release that does. A release must never add a symbol that an earlier
  one could already have bound; only a new libgit2 version brings new
  symbols.
- The API's current bar is JGit parity, and wrapping the rest is the
  longer-term direction; see [feature complete](feature-complete.md).

## Gap found and closed

A check of the library's export table found the rule unmet before #22 (not an
owner input). The built library exported 989 `git_` functions, and 111 were
neither bound nor listed. They live in `git2/sys/*.h` headers that jextract
and `BindingsCoverageTest` never scanned.

#22 (merged as 4a5beae) closed it, so `2.0.0-rc.1-3` binds every exported
symbol:

- jextract reads one header, `libgit2/src/jextract/libgit2.h`, which includes
  `git2.h` and all 24 `git2/sys/*.h` headers. It also declares
  `git_config_unlock`, which libgit2 exports but declares only internally.
- `BindingsCoverageTest` reads the loaded library's real export table (ELF,
  Mach-O and PE, parsed in Java) and fails on any exported `git_` symbol in
  neither list.
- Final counts on linux-x86_64: 989 exported, all 989 bound. `includes.txt`
  has 2,108 entries. `not-bound.txt` has 58: 5 functions declared but not
  exported, 50 opaque structs, 3 libssh2 types.
- The api still builds against rc.1-2. The PR that moves it to rc.1-3 must
  list the new functions in `not-wrapped.txt`.

## How it is applied

- `BindingsCoverageTest` fails until every header symbol is in
  `libgit2/src/jextract/includes.txt` or `not-bound.txt` (#2).
- `not-bound.txt` holds only three kinds of symbol; on every libgit2 bump an
  agent reviews the headers and binds what is missing (#21). The rules are in
  the root AGENTS.md, Modules.
- The first bump under that rule, libgit2 2.0.0
  ([#196](https://github.com/marvinformatics/libgit4j/pull/196)): 45 symbols
  added to `includes.txt` (the new status API, `git_index_update_t`);
  `git_status_list_get_perfdata`, `git_status_opt_t` and
  `GIT_STATUS_OPT_NO_REFRESH` removed; in `not-bound.txt` the opaque
  struct `git_status_list` gave way to `git_status`, and
  `git_status_list_byindex` is listed as declared but not exported.
  `GIT_STATUS_OPT_NO_REFRESH` left the bindings only because of a typo in
  libgit2's `deprecated.h`; it and `git_status_list_byindex` return in a
  `libgit2/` PR once a libgit2 release has
  [libgit2#7619](https://github.com/libgit2/libgit2/pull/7619)
  ([upstream fixes](upstream-libgit2-fixes.md)). The api moved to
  it in [#198](https://github.com/marvinformatics/libgit4j/pull/198):
  `statuses()` runs on `git_status_workdir`, and what is not wrapped yet,
  such as `git_status_get_perfdata`, is in `not-wrapped.txt`.
- `ApiCoverageTest` fails unless every bound function is called by the api or
  listed in `api/src/test/resources/not-wrapped.txt` with a reason (#23). The
  [master plan](../plan/master-plan.md) groups that list by area.

Related: [the libgit2 module](../concepts/libgit2-module.md),
[one big release](one-big-release.md).
