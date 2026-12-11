---
type: decision
title: macOS and Windows HTTPS tests trust a throwaway CA on CI only
updated: 2026-12-11
sources:
  - owner dialog 2026-12-10 on the HTTPS test
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# macOS and Windows HTTPS tests trust a throwaway CA on CI only

## Order

Dialog, 2026-12-10, "HTTPS test: how should macOS and Windows be covered?":
"Trust CA on CI only"

## How it is applied

- `.github/scripts/trust-test-ca.sh` creates a throwaway ECDSA P-256 CA, adds
  it to the System keychain or the LocalMachine Root store, and removes it at
  the end of the job.
- Locally on macOS and Windows the trusted-CA test runs only when
  `LIBGIT4J_IT_TRUSTED_CA_DIR` is set. Linux trusts the CA through
  `SSL_CERT_FILE`. Every platform checks that an untrusted CA fails.
- No RSA anywhere in test keys.

## Replaced

A Linux-only HTTPS test.

See [testing](../concepts/testing.md).
