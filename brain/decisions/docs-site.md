---
type: decision
title: A published docs site, updated in the same PR as every change
updated: 2026-12-13
sources:
  - owner 2026-12-10T09:19
  - owner 2026-12-10T09:22
  - https://github.com/marvinformatics/libgit4j/pull/1
  - owner dialog 2026-12-13 "Fix PR + manual run (Recommended)"
  - https://github.com/marvinformatics/libgit4j/pull/186
---

# A published docs site, updated in the same PR as every change

## Orders

- 2026-12-10T09:19: "make sure the project is well documented and docs
  published"
- 2026-12-10T09:22: "make sense, publish docs covering plans for now, have a
  new agent on it"
- Dialog, 2026-12-13. Question: "libgit2 rc.1-4 is released, but the
  docs site deploy failed: the re-run left two "github-pages" artifacts
  in one run, so deploy-pages refused (a bug in #156's wiring). The
  live site still shows the older Javadoc. How should the site be
  fixed?" Answer: "Fix PR + manual run (Recommended)".

## How it is applied

- Jekyll with the just-the-docs theme in `docs/`, deployed to GitHub Pages at
  https://marvinformatics.github.io/libgit4j/ by `docs.yml` (#1).
- Every API or build change updates `docs/` in the same PR (root AGENTS.md,
  Docs).
- Planned: aggregated Javadoc at `/libgit4j/api/`, tracking `main`, while
  each release's Javadoc stays on Central (manager's decision); a refresh
  of the pages that still describe the spike and the JGit module. See the
  [master plan](../plan/master-plan.md).
- A re-run must not break the deploy: the docs build names its Pages
  artifact `github-pages-<attempt>` and passes the name to the deploy
  job as an output, so both a full re-run and a deploy-only re-run
  deploy exactly one artifact
  ([#186](https://github.com/marvinformatics/libgit4j/pull/186), merged
  as 09b4f37). The manager's manual `docs.yml` run on `main` on
  2026-12-13 deployed the site with the rc.1-4 Javadoc ("Fix PR +
  manual run (Recommended)").

Related: [docs by tested examples](docs-by-tested-examples.md).
