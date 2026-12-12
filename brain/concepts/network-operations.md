---
type: concept
title: Network operations, with credentials, retries, logging and cancellation
updated: 2026-12-12
sources:
  - owner dialog 2026-12-10 on retries and a reporter
  - owner dialog 2026-12-10 "Retryer.NEVER"
  - https://github.com/marvinformatics/libgit4j/pull/6
  - https://github.com/marvinformatics/libgit4j/pull/9
  - https://github.com/marvinformatics/libgit4j/pull/20
  - docs/planned-api.md
---

# Network operations, with credentials, retries, logging and cancellation

Clone, fetch, push, submodule update and submodule add share one
`FetchOptions` and one runner.

## Credentials

- `FetchOptions.credentials(user, password)` answers once, then fails with
  `AUTH`.
- Credentials go only to the origin (scheme, host, port) of the URL they are
  bound to. With credentials set, redirects to another host are refused.
- URLs are redacted, failing closed, before they reach a log or an exception;
  the native password copy is zeroed after libgit2 copies it.

## Retries

- `Retryer.NEVER` is the default. `Retryer.Default` uses git's
  `http.maxRetries`, `http.retryAfter` and `http.maxRetryTime` meanings.
- The owner asked for it on 2026-12-10: "does it make sense for us to offer a
  configuration to configure retrier. Like feign Retryer. Then, we can offer
  a vanilla implementation and people can op-in into better/more complex
  implementations, like resilience4j (which we might offer as a module)". A
  resilience4j module was floated, never ordered.
- Only transient network failures retry: timeouts, EOF, an unreachable
  server, HTTP 5xx or 429, a dropped connection.
- The library owns idempotency: before a retry, and after a final failure,
  it undoes what the attempt created (clone target, `.git/modules/<path>`,
  submodule path), like git.

## Logging

`Logger` with `NONE`, `BASIC`, `FULL` and overridable events. The default
writes git-CLI-style lines to `System.Logger`, progress at most once a second.
Dialog, 2026-12-10, which reporter to use by default: "java logger is fine,
the default reporter could be as details as git cli commands ... and swap to
slf4j". Callers can plug in their own.

## Cancellation and timeouts

- A thread interrupt cancels the operation (`isCancelled()`), and the
  interrupt flag is restored.
- Timeouts are process-wide; see [global timeouts](../decisions/global-timeouts.md).

## Behaviour that follows git or libgit2

- Shallow SHA-256 clone: probe the remote's format first, then create the
  repository in it.
- Shallow submodule update: fetch the default branch at that depth, then the
  recorded commit by id only if still missing.
- Local submodule URLs need `allowFileProtocol(true)`
  ([accepted safety defaults](../decisions/accepted-safety-defaults.md)).
- Redirects: see [redirects](../decisions/redirects-follow-libgit2.md).

The [master plan](../plan/master-plan.md) lists what libgit2 itself cannot do.
