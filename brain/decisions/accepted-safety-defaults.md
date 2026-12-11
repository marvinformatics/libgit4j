---
type: decision
title: Safety defaults the owner accepted
updated: 2026-12-11
sources:
  - owner 2026-12-10T12:37
  - owner dialog 2026-12-10 "Change some"
  - https://github.com/marvinformatics/libgit4j/pull/6
---

# Safety defaults the owner accepted

## Order

2026-12-10T12:37: "I will leave for one hour +, keep going while I'm away,
decide any questions agent have for me, and once I'm back ask me to double
check". On return the owner reviewed seven calls, changed four (merge method,
Windows redirects, handles, HTTPS test) and kept the rest ("Change some").

## Kept

- **Local submodule URLs are refused by default**, as git does since 2.38.1
  (`protocol.file.allow=user`). `FetchOptions.allowFileProtocol(true)` opts
  in.
- **Submodule update refuses a non-empty path** with `EXISTS`, like
  `git submodule update`, so a retry never wipes existing files.
- **RHEL-family CA bundle.** The bundled Linux OpenSSL looks only in
  `/etc/ssl`; when `/etc/ssl/cert.pem` is missing and `SSL_CERT_FILE` unset,
  libgit4j adds the distribution bundle. CI no longer runs a RHEL-family row
  (see [vanilla runners](vanilla-runners.md)).

The changed ones: [squash-only](squash-only.md),
[redirects](redirects-follow-libgit2.md), [strong handles](strong-handles.md),
[HTTPS test CA](https-test-ca-on-ci.md).
