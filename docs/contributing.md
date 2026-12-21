---
title: Contributing
nav_order: 8
---

# Contributing

Rules for building, binding, code style and git live in
[AGENTS.md](https://github.com/marvinformatics/libgit4j/blob/main/AGENTS.md),
for people and coding agents alike. In short:

- Work on a branch and open a pull request; only signed commits that change
  nothing but `brain/` are pushed straight to `main`, through
  `.githooks/pre-push` (`git -c core.hooksPath=.githooks push`), which also
  refuses merge commits and deleting `main`.
- PRs merge by squash, with the PR title as the one-line message.
- Changes under `libgit2/` go in a pull request of their own, never mixed with
  api changes; merging one publishes a new libgit4j-libgit2.
- `main` is protected: apart from brain-only pushes, it only changes through
  squash-merged pull requests with green CI, keeps a linear history, and
  cannot be deleted or force-pushed; for an admin's brain-only push the hook,
  not the ruleset, holds those. The required check is `ci`, a job in
  `build.yml` that fails unless the brain check and every test row passed; a
  pull request that changes only markdown no Java code reads runs the brain
  check alone.
- A pull request runs one test row, linux-x86_64, or every platform, as
  `main` does, when it changes `libgit2/`. Run the suite on your own OS
  before opening one.
- While a test row failed or was skipped in `main`'s latest finished Main
  run, `ci` fails on every pull request that changes more than markdown. Only
  the pull request that fixes `main` merges then, with an admin's bypass. A
  failed deploy or publish, or a macOS row cancelled without a runner, does
  not count. A cancelled Main run is passed over only when none of its test
  rows ran. A Main run still in progress for the pull request's base only
  adds a notice; the gate still reads the latest finished run.
- Sign off and sign commits: `git commit -s -S`.
- Every API or build change updates `docs/` in the same pull request.
- `brain/` records the owner's decisions and the master plan of features;
  read `brain/index.md` before starting.

## Docs

The site is built with Jekyll and the just-the-docs theme from `docs/`, and
published to GitHub Pages when `docs/` changes on `main`; pull requests build it
as a check.
To build it locally with the same image the workflow uses, into `_site/`:

```bash
mkdir -p _site
docker run --rm -u "$(id -u):$(id -g)" \
  -v "$PWD/docs:/github/workspace/docs:ro" -v "$PWD/_site:/github/workspace/_site" \
  -e GITHUB_WORKSPACE=/github/workspace -e INPUT_SOURCE=docs -e INPUT_DESTINATION=_site \
  -e GITHUB_REPOSITORY=marvinformatics/libgit4j \
  ghcr.io/actions/jekyll-build-pages:v1.0.13@sha256:6791ebfd912185ed59bfb5fb102664fa872496b79f87ff8b9cfba292a7345041
```

The theme is pinned by commit in `docs/_config.yml` (`remote_theme`).
Dependabot does not track Jekyll remote themes, so it is bumped by hand: take
the commit behind the new just-the-docs release tag
(`gh api repos/just-the-docs/just-the-docs/commits/<tag> --jq .sha`), update the
SHA and its version comment, and check the build on the pull request.
