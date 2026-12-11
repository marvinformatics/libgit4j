---
type: decision
title: Document by examples, each backed by a test
updated: 2026-12-11
sources:
  - owner 2026-12-10T18:51
  - owner dialog 2026-12-10 "Document what exists"
  - https://github.com/marvinformatics/libgit4j/pull/15
  - https://github.com/marvinformatics/libgit4j/pull/20
---

# Document by examples, each backed by a test

## Orders

- 2026-12-10T18:51: "just document using several examples.... does jgit have
  official documentation or examples?! Use that as a sample of examples we
  need documented"
- Dialog, 2026-12-10, told JGit's examples cover 68 tasks and libgit4j about
  10: "Document what exists".

## How it is applied

- `docs/examples.md` shows each `DocsExamplesIT` test body verbatim;
  `DocsExamplesTest` fails when the page and the tests differ (#15).
- Examples grow with the API (#20 added commit, branch, tag, push and
  submodule add).
- `docs/coming-from-jgit.md` lists the JGit tasks not covered yet.

Related: [docs site](docs-site.md), [JGit compatibility dropped](jgit-compat-dropped.md),
[testing](../concepts/testing.md).
