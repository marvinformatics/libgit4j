---
type: decision
title: Bump PRs come from the marvinformatics GitHub App
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 "Use a GitHub App"
  - owner dialog 2026-12-10 on a generic org bot
  - owner 2026-12-10T12:06
  - https://github.com/marvinformatics/libgit4j/pull/2
---

# Bump PRs come from the marvinformatics GitHub App

## Orders

- Dialog, 2026-12-10, on the missing `BUMP_TOKEN`: "Use a GitHub App".
- 2026-12-10T12:06: "setup the github app for marvinformatics"
- Dialog: "I created it, but I think should be a generic bot for
  marvinformatics org, not libgit4j only"; then "All repositories
  (Recommended)" and "Renamed and installed".

## How it is applied

- The app is `marvinformatics`, installed on all org repos. Its ID and key are
  the org secrets `BOT_APP_ID` and `BOT_PRIVATE_KEY`, for Actions and
  Dependabot.
- Bump PRs are opened, committed and signed off as `marvinformatics[bot]`
  through `actions/create-github-app-token`, so their checks run. There is no
  `GITHUB_TOKEN` fallback.
- The libgit2 build bump runs on `pull_request`, not `pull_request_target`
  (#8).

See [release and publish](../concepts/release-and-publish.md).
