---
type: decision
title: Test real git on SHA-1 and SHA-256 without duplicating tests
updated: 2026-12-11
sources:
  - owner 2026-12-10T11:14
  - https://github.com/marvinformatics/libgit4j/pull/10
  - https://github.com/marvinformatics/libgit4j/pull/12
---

# Test real git on SHA-1 and SHA-256 without duplicating tests

## Order

2026-12-10T11:14: "BTW, one thing libgit4j needs is a set of test that make
sure git is actually working. Probably draw inspiration from the tests git2-rs
and LibGit2Sharp have that test real git repos. And probably have all tests
running on sha1 and sha256 (without duplicating code, just an arg or something
that flick between the 2 of them)"

## How it is applied

- `@BothFormats` runs every test of a class once per `ObjectFormat` (#10); all
  server-backed ITs use it since #12.
- The git CLI builds the fixtures and checks what libgit4j wrote.
- SHA-256 is the reason libgit4j exists: JGit's `ObjectId` is fixed at 20
  bytes.

See [testing](../concepts/testing.md).
