---
type: decision
title: CI on the most vanilla GitHub-hosted runners, with heavy caching
updated: 2026-12-12
sources:
  - owner 2026-12-10T15:35
  - owner 2026-12-11T00:24
  - owner 2026-12-11T00:25
  - owner 2026-12-11T00:30
  - https://github.com/marvinformatics/libgit4j/pull/16
  - https://github.com/marvinformatics/libgit4j/pull/18
---

# CI on the most vanilla GitHub-hosted runners, with heavy caching

## Orders

- 2026-12-10T15:35: "please cache maven dependencies and wraper"
- 2026-12-11T00:24, on container steps in a warm-up job: "why are these
  necessary?"
- 2026-12-11T00:25: "why can't we use regular ubuntu base on gha?"
- 2026-12-11T00:30: "I want gha running on the most vanilla runner github
  offers. no eclipse-temurin, no AlmaLinux, and no similar creativity on mac
  nor windows. and heavy caching on java install, on mvn wrapper, on maven
  dependencies. warm up should take less then 10 seconds on a follow up"

## How it is applied

- api and test jobs run directly on `ubuntu-24.04`, `ubuntu-24.04-arm`,
  `macos-latest`, `macos-15-intel`, `windows-2025`, `windows-11-arm`: no
  `container:`, no package installs, the runner's own git (#16). Apple
  Silicon rows moved from `macos-15` to `macos-latest` in #22
  ([macos-latest](macos-latest.md)).
- The JDK, the Maven wrapper and the Maven repository are cached; a warm
  warm-up runs no Maven and takes 7 to 11 s (#16). The JDK version lives in
  `.java-version` (#18).
- Lost on the way: the AlmaLinux 8 row (RHEL CA bundle end to end, glibc 2.28
  loading). Unit tests still cover the bundle choice.
- The libgit2 native build keeps its manylinux container; see
  [conflicts.md](../conflicts.md).

## Replaced

Test rows inside `eclipse-temurin:25` and AlmaLinux 8 containers, with git
pinned from Launchpad and AlmaLinux (#10, #12).

See [CI and caching](../concepts/ci-and-caching.md).
