---
layout: default
title: Contributing
nav_order: 8
---

# Contributing

Rules for building, binding, code style and git live in
[AGENTS.md](https://github.com/marvinformatics/libgit4j/blob/main/AGENTS.md),
for people and coding agents alike. In short:

- Work on a branch and open a pull request; nothing is pushed to `main`.
- Sign off and sign commits: `git commit -s -S`.
- Every API or build change updates `docs/` in the same pull request.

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
