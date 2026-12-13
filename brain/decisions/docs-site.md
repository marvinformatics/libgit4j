---
type: decision
title: A published docs site, updated in the same PR as every change
updated: 2026-12-13
sources:
  - owner 2026-12-10T09:19
  - owner 2026-12-10T09:22
  - https://github.com/marvinformatics/libgit4j/pull/1
---

# A published docs site, updated in the same PR as every change

## Orders

- 2026-12-10T09:19: "make sure the project is well documented and docs
  published"
- 2026-12-10T09:22: "make sense, publish docs covering plans for now, have a
  new agent on it"

## How it is applied

- Jekyll with the just-the-docs theme in `docs/`, deployed to GitHub Pages at
  https://marvinformatics.github.io/libgit4j/ by `docs.yml` (#1).
- Every API or build change updates `docs/` in the same PR (root AGENTS.md,
  Docs).
- Planned: aggregated Javadoc at `/libgit4j/api/`, tracking `main`, while
  each release's Javadoc stays on Central (manager's decision); a refresh
  of the pages that still describe the spike and the JGit module. See the
  [master plan](../plan/master-plan.md).

Related: [docs by tested examples](docs-by-tested-examples.md).
