# Log

Append-only. One entry per ingest, newest last.

## 2026-12-11

- Built the brain from every libgit4j owner message and dialog answer from
  2026-12-10 and 2026-12-11, PRs #1 to #24, `docs/`, the workflows,
  `not-wrapped.txt` and the jextract lists.
- Wrote the [master plan](plan/master-plan.md), 29 decision pages, 7 concept
  pages and [conflicts.md](conflicts.md): five resolved conflicts, one open
  (macOS CI time limit against the no-timeout-bumps rule).
- Folded in three owner dialog answers:
  - "Allow longer mac waits" resolves the macOS conflict as a narrow
    runner-capacity exception, now also in the root AGENTS.md.
  - "it's a reproducible process, I'm happy" marks the jextract-module ask
    satisfied.
  - "feature compatible with jgit examples", plus "expose the kitchen sink"
    for the bindings, sets the API's bar and closes the "80 examples"
    question. This opens a new conflict with the AGENTS.md rule "The public
    API wraps every libgit2 capability".
- Resolved the API-scope conflict with the owner's answer: "`libgit4j-libgit2
  2.0.0-rc.1-3` must expose everything libgit2 offers. libgit4j for now, is
  good enough with jgit feature parity". The root AGENTS.md now says this,
  and no conflict is open.
- Recorded "For now, feel free to merge if Mac failed due to lack of
  runners". It is a temporary exception to the green-CI merge rule, for
  macOS rows that never got a runner, merged by admin bypass. It is now in
  the root AGENTS.md and [macOS runner capacity](decisions/macos-runner-capacity.md).
- Merged `main` at 0f1df92 (#24, #26, #27) and recorded what it changed:
  - the `java.io.File` rule is done (#24);
  - the read side is done (#26), and 629 functions are left to wrap;
  - only `main` saves caches, and macOS jobs that never got a runner re-run
    automatically (#27).
- Applied the review's should-fixes: reviewers are exempt from reading the
  brain as context, the session strips other projects before forwarding, the
  HTTPS row cites #2, and only inline links are allowed.
- #25 merged as 7e5020b.
- Added the writing rule: refer to the owner as "the owner" or "they".
- Corrected a fact (not an owner input): libgit4j-libgit2 did not bind every
  symbol. On `main` 111 of the 989 exported `git_` functions, all in
  `git2/sys/*.h`, are neither bound nor listed. #22 binds them and tests
  against the real export table, so rc.1-3 is the first release that truly
  binds everything.
- #19 merged as 468d019: every registry and the GitHub release take a
  version's files from whichever registry already has it. The first GitHub
  Packages run was in progress.
- #28 merged as 3b5dd1a.
- Corrections to the entries above, from the manager's review of #28:
  - the writing rule on how to refer to the owner came from the manager, not
    the owner;
  - until #22 merges, rc.1-3 is meant to be, not is, the first release that
    binds everything.
  - The 989/111 gap now lives only in
    [bind and wrap everything](decisions/bind-and-wrap-everything.md), which
    also lists #22 as a source; the other pages link to it.
- Owner: "the brain builder agent is allowed to do whatever changes it want
  to brain straight to main". This conflicts with "Never push to `main`",
  "Brain changes go through a PR" and the "Protect main" ruleset. Asked in
  the dialog, the owner answered "Keep it as it is", so brain PRs keep the
  fresh review and the manager's merge. Recorded in [conflicts.md](conflicts.md).
- Owner: "macos-latest it is". The macos-15 arm64 pool kept failing to give
  jobs a runner. Every Apple Silicon row (tests and the libgit2 native build)
  moves to `macos-latest` in #22; Intel stays on `macos-15-intel`, and the
  library's minimum macOS is pinned in the build. New page:
  [macos-latest](decisions/macos-latest.md). Also noted that aarch64 and
  arm64 are the same architecture.
- Owner dialog: "Release 0.2.0 now (Recommended)", choosing "Cut 0.2.0 from
  main today (write and read sides, NIO, publishing) and publish it to GitHub
  Packages. JGit parity moves to 0.3.0." 0.2.0 is cut from `main` as it
  stands; the JGit-parity bar and the one big release now apply to 0.3.0.
  Listed in [conflicts.md](conflicts.md) as an amendment.

## 2026-12-12

- #22 merged as 4a5beae. libgit4j-libgit2 2.0.0-rc.1-3 builds SSH through the
  system ssh and binds every exported symbol: 989 of 989, `includes.txt` 2,108
  entries, `not-bound.txt` 58. `BindingsCoverageTest` reads the library's
  export table. Apple Silicon rows run on `macos-latest`, with the minimum
  macOS pinned at 11.0. The "meant to be" and "in progress" statements are
  now facts.
- Owner, asked how to handle #22 with Central blocked: "We got extra limits
  on central. Release central and ghrc". Central accepts uploads again, and
  every release goes to both registries: rc.1-3, 0.2.0, and v0.1.0
  re-published to Central. The statements that Central refused uploads until
  2027-01-01 are gone.
- Owner: "Release on central been identical is not enough. Must have same
  checksum and signatures". Every registry holds byte-identical artifacts,
  `.asc` signatures and checksum files, each version signed once, with a
  cross-registry check. New page:
  [identical artifacts and signatures](decisions/identical-artifacts-and-signatures.md);
  planned.
- Owner dialog on that decision:
  - "Probe, then delete it (Recommended)": a throwaway CI publish finds out
    whether GitHub Packages keeps uploaded checksum files and accepts new
    files on an existing version.
  - "Fix rc.1-2 too": rc.1-2 is deleted from GitHub Packages and re-uploaded
    to match Central byte for byte; 0.1.0 is deleted from GitHub Packages and
    published to both through the sign-once flow.
- Corrected the earlier "being released" statements: rc.1-3 (run cancelled)
  and 0.2.0 (run failed before building) are not published yet, and both
  wait for the sign-once flow.
- Probe result (CI run 48909321037; the probe package was deleted):
  - GitHub Packages ignores uploaded checksum files and serves its own
    `.md5`, `.sha1` and `.sha256`, lowercase with no trailing newline.
  - It accepts new files on an existing version and refuses overwrites with
    409.
- Owner, on rc.1-2's newline-terminated Central checksums: "Line ending on
  checksum been different, I can live with that. The important bit is the
  jars been exact copies". This replaces the delete-and-re-upload plan:
  - no deletions;
  - `.asc` files are added to rc.1-2 and 0.1.0 on GitHub Packages, and 0.1.0
    goes to Central signed once;
  - new versions write Central checksums in GitHub's format;
  - the cross-registry check compares artifacts and signatures byte for
    byte, and checksums by value.
  Listed in [conflicts.md](conflicts.md) as an amendment.
- Correction: the earlier entry saying rc.1-3 was not published was wrong.
  Main run 48909307494 (on 71196cc, #29's merge) published it under the flow
  before #31 to Central and GitHub Packages, with the
  `libgit2-v2.0.0-rc.1-3` release. Its jar, pom and their `.asc` are
  byte-identical on both registries.
- rc.1-1 is on Central only; under the rule it gets a GitHub Packages copy
  (Central's files plus `.asc`), planned with the rc.1-2 and 0.1.0 repair.
- #29 merged: `main` is on `0.3.0-SNAPSHOT`. v0.2.0 was cut at 3b5dd1a
  against rc.1-2. Its first run failed when the package job's `wget` of
  `apache-maven-4.0.0-rc-7-bin.zip` failed. 0.2.0 is on GitHub Packages with
  `.asc` and being published to Central.
- #31 merged as f93d950: each version is signed once, the `.asc` files travel
  to both registries, Central gets checksums in GitHub's format, and a
  compare-registries check runs after every publish. The package job restores
  the Maven wrapper from the cache. Pages updated:
  [identical artifacts and signatures](decisions/identical-artifacts-and-signatures.md),
  [release and publish](concepts/release-and-publish.md),
  [master plan](plan/master-plan.md),
  [one big release](decisions/one-big-release.md),
  [SSH exec](decisions/ssh-exec.md).
- Manager-verified: release run 48912961281 published libgit4j-api 0.2.0 to
  Central and GitHub Packages. All eight files (four artifacts, four `.asc`)
  are byte-identical, and compare passed with every checksum matching. Main
  run 48912947131 added rc.1-3's `.asc` files to GitHub Packages, and its
  compare passed.
- Correction to the rc.1-3 entry above: it was not identical on both
  registries right after run 48909307494. That run signed it on Central and
  put it on GitHub Packages without `.asc`. The manager's hash check came
  after run 48912947131 had added the `.asc` files to GitHub Packages; that
  run's compare passed and all eight files are identical on both.
- Correction to the "Release central and ghrc" entry above: v0.1.0 was never
  on Central, so it is to be published to Central for the first time, not
  re-published. The state pages say so.
- Owner dialog, asked when to release 0.3.0 after #40 to #49 merged (JGit
  parity list done, SSH through rc.1-3, interactive rebase not included, one
  Windows error-mapping PR left): "After the next PR (Recommended)", that is,
  cut v0.3.0 to Central and GitHub Packages, signatures checked on both, once
  #50 merges. Recorded in [one big release](decisions/one-big-release.md) and
  the [master plan](plan/master-plan.md), which also lists #40 to #50 and the
  libgit2 behaviours found along the way: a stash of some paths resets the
  whole work tree (#46), `REMOVE_UNTRACKED` needs no `FORCE` (#42), a
  threshold of 0 means the default (#38), and WinHTTP's `GENERIC` for a 401
  without credentials plus the default-credentials fallback (#49, #50).
- Open in [conflicts.md](conflicts.md): `docs/coming-from-jgit.md` still lists
  JGit tasks libgit2 can do (read trees, file at a commit, list remotes,
  amend, fetch with prune, and others), while 0.3.0, recorded as every JGit
  example libgit2 can do, is to be cut after #50. Raised with the manager.
- Two review nits on
  [identical artifacts and signatures](decisions/identical-artifacts-and-signatures.md):
  the 0.1.0 bullet says "for the first time", and a long line is rewrapped.
- Owner dialog, asked which wins: "Full JGit parity first (Recommended)".
  0.3.0 waits until every JGit task libgit2 can do works, one PR at a time.
  This supersedes the "After the next PR" release order above. The conflict
  is moved to resolved in [conflicts.md](conflicts.md); the master plan gets
  a "Still needed for 0.3.0" list.
- Correction to the "After the next PR" entry above: "the JGit-parity list"
  in that question was the manager's wording. It narrowed the owner's
  2026-12-11 order, and the owner corrected it.
- Owner: "Why pushing sha 256 can't be done? To test if we can clone sha256
  we need to push it too, right?" Manager's facts: libgit2's push never sends
  the `object-format` capability (`smart_protocol.c`, `gen_pktline`), which
  git's `receive-pack` requires for SHA-256, so libgit2 doesn't yet rather
  than can't; SHA-256 clone and fetch are tested over HTTP from git-CLI
  fixtures served by `git http-backend`, without pushing.
- Owner dialog on that fix: "Upstream only, wait". No local libgit2 patches;
  the fix goes to libgit2 and `NOT_SUPPORTED` stays until a libgit2 release
  has it. SHA-256 push stays local-only for 0.3.0. New
  [upstream fixes](decisions/upstream-libgit2-fixes.md); the master plan's
  "cannot do" entry now says the upstream PR is pending.
- Owner: "PRs that are brain only need a much lighter build. No need to build
  java code on .md changes". New
  [light CI for docs-only PRs](decisions/light-ci-for-docs-only.md): only the
  brain validation runs and `ci` still reports; a CI PR after #50 implements
  it.
- Owner: "What about LFS support?" Manager's facts: libgit2 has no LFS and
  runs no external filter commands, but its filter API (`git_filter_register`
  and friends) is bound, so libgit4j can build LFS in Java as JGit's
  `org.eclipse.jgit.lfs` does. Owner dialog: "In 0.3.0, last (Recommended)".
  LFS moves from the master plan's "cannot do" list, where it was wrongly
  listed as impossible, to the last row of "Still needed for 0.3.0";
  [feature complete](decisions/feature-complete.md) says the same.
- Owner: "If you need to write a LFS client, use feign and consider doing LFS
  on its own module, so opt in". New [LFS module](decisions/lfs-module.md):
  `libgit4j-lfs` (`com.marvinformatics.libgit4j.lfs`), opt-in, its LFS HTTP
  client written with Feign, active through `ServiceLoader` once on the
  classpath. `libgit4j-api` takes no Feign dependency and grows public filter
  and pre-push hooks for it. The master plan gets a Modules section.
- From #54's review: the owner said "consider" a module of its own; the
  manager settled it as a separate module, and `ServiceLoader` activation is
  the manager's design. The other bindings ship no LFS in core, and
  LibGit2Sharp users plug it in through the filter API. The light-CI rule is
  #52's: only `.md` changes, except `docs/examples.md` and anything under
  `libgit2/`.
- The upstream fix for SHA-256 push is
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568), pending. It
  sends `object-format` on push, fails early when the object formats differ,
  and adds tests over `git://`, not HTTP or SSH. Linked from
  [upstream fixes](decisions/upstream-libgit2-fixes.md) and the master plan.
- Owner: "How many agents working in parallel on examples?" Owner dialog:
  "Two agents (Recommended)". Agent A takes groups 1, 3 and 5 and
  interactive rebase; agent B takes groups 2, 4 and 6, the LFS filter and
  pre-push hooks, and the SSH design note. That split is the manager's; the
  option text put diffs on the read side, but they are in group 4. Recorded in
  the [master plan](plan/master-plan.md)'s Delivery section. Raised with the
  manager: the plan's question counted interactive rebase in the 0.3.0 work,
  while the brain records it as deferred past 0.3.0.
- Owner: "One extra agent to LFS". Three coding agents now: A keeps groups
  1, 3 and 5 and interactive rebase; B keeps groups 2, 4 and 6 and the SSH
  design note; C does LFS end to end, the api's filter and pre-push hooks
  (moved from B) and then the `libgit4j-lfs` module. Master plan Delivery
  section updated.
- Manager's decision, from "Full JGit parity first": interactive rebase is
  in 0.3.0. "Deferred" came from the superseded "After the next PR" order;
  JGit has interactive rebase, so squash, fixup, reword and edit are in if
  libgit2's rebase API can do them, and only exec is out. Updated
  [one big release](decisions/one-big-release.md), the 0.3.0 milestone and
  the "Still needed for 0.3.0" list. This settles the question raised above.
- Owner: "Have agents talked with brain agent and asked for changes?" Owner
  dialog: "Keep it through me". Only the manager sends input to the brain
  agent; coding agents don't message it, and the manager relays their
  findings. A direct message from a coding agent is not acted on and goes to
  the manager. Recorded in [the OKF brain](decisions/okf-brain.md) and the
  ingest steps of [the schema](AGENTS.md).
- #52 merged as e766702: the brain check is `.github/scripts/CheckBrain.java`,
  run locally through `BrainTest` and in CI by the `brain` job. PRs that
  change only `.md` files run only that job, except `docs/examples.md` and
  anything under `libgit2/`. Updated [the schema](AGENTS.md)'s Validation
  section, [testing](concepts/testing.md),
  [light CI for docs-only PRs](decisions/light-ci-for-docs-only.md) and the
  master plan's Delivery row.
- Owner dialog, on a leftover first draft of the brain (17 pages, never
  pushed): "Diff it first". Compared with this brain; brought over what only
  the draft had, each cited to the owner's words:
  - [git2-rs core](decisions/git2-rs-core.md): "jgit ain't it", the
    git-CLI naming orders and the Java-conventions order;
  - [working with the owner](decisions/working-with-the-owner.md): the
    standing review order, the draft-PR first pass, plain-words commands;
  - [network operations](concepts/network-operations.md): the Retryer and
    reporter orders, and the resilience4j module that was floated only;
  - [release and publish](concepts/release-and-publish.md): the ed25519
    release key;
  - the [master plan](plan/master-plan.md): move to libgit2 2.0.0 final,
    the deferred security follow-ups and an OpenRewrite pass (listed open on
    2026-12-11), and the stale `README.md`.
- Manager-relayed findings from the coding agents: `git_remote_rename` in
  libgit2 2.0.0-rc.1 half renames a remote with extra fetch refspecs and
  writes config values back unescaped; libgit4j refuses both with
  `NOT_SUPPORTED` (#56), and both go upstream. SSH design note: a
  per-operation wrapper program was judged not worth it; the owner is being
  asked. Recorded in the [master plan](plan/master-plan.md).
- Owner, answering the SSH-keys dialog with a question: "Let's see if I
  understand this. We picked a ssh implementation that lead into this
  limitation?! And picking a different implementation (libssh2) is a very
  of jail card?" Nothing decided. Recorded as an open question on
  [SSH exec](decisions/ssh-exec.md): `exec` went against the four-bindings
  consensus (git2-rs, pygit2 and Rugged use libssh2, only LibGit2Sharp uses
  exec), with only "no new native dependency" as the reason. The manager
  calls that its own slip in #22, not an owner conflict.
- Owner dialog: "Switch to libssh2 (Recommended)". New
  [SSH through libssh2](decisions/ssh-libssh2.md) supersedes
  [SSH exec](decisions/ssh-exec.md), whose history stays; the open question
  is resolved. The master plan lists the libssh2 `libgit2/` PR (rc.1-4, the
  number may shift) and the SSH key and host-key API as 0.3.0 work for
  agent A.
- Owner: "Are there any other choices when building libgit2 that we must
  revisit/draw inspiration/follow consensus from other projects that use
  libgit2". Recorded in
  [follow the other bindings](decisions/follow-other-bindings.md) and the
  master plan: every libgit2 build option gets reviewed against the four
  bindings' consensus. A research agent is comparing them; nothing decided.
- From #60's review: the master plan's two SSH paragraphs are merged, with
  `GIT_SSH`. The security follow-ups row is split by item, checked on
  `main`: ownership and `safe.directory` done (#9, #11); the sideband line
  buffer (no size limit) and libgit2 removing its working directory planned.
- Owner: "Keep working with snapshots until all examples we are going to
  implement are implemented. Publish snapshots to ghrc only." Owner dialog,
  asked whether that covers libgit4j-libgit2 despite the AGENTS.md line on
  publishing every new version to Central: "Both as snapshots". New
  [snapshot phase](decisions/snapshot-phase.md): libgit4j `0.3.0-SNAPSHOT`
  and libgit4j-libgit2 snapshots go to GitHub Packages only until every
  planned 0.3.0 example works, then both go to Central together. It amends
  [libgit2 versioning](decisions/libgit2-versioning.md) for the phase;
  recorded as resolved in [conflicts.md](conflicts.md). Agent A owns the CI
  change, before the libssh2 PR.
- From #61's review: 0.3.0 targets the libssh2 build of libgit4j-libgit2,
  not rc.1-3; agent B's SSH design note is done and dropped from its list;
  [SSH exec](decisions/ssh-exec.md)'s resolved question is cut to one
  line, its history kept here.
- The libgit2 build-option review is done, against git2-rs libgit2-sys
  0.19.0-rc.1+2.0.0-rc.1, pygit2 v1.21.0, Rugged v1.9.6 and
  LibGit2Sharp.NativeBinaries 2.0.324. New
  [libgit2 build options](decisions/libgit2-build-options.md):
  - kept, as the consensus: SecureTransport, WinHTTP, sha1dc, SHA-256 on the
    HTTPS backend, NTLM, builtin regex, llhttp and xdiff, deprecated APIs,
    hidden symbols, and Linux CA lookup with the distro fallback;
  - manager decisions, in the libssh2 PR: Negotiate on macOS, libssh2 on
    static OpenSSL on all six platforms (not WinCNG: no ed25519),
    `no-autoload-config` on macOS and Windows, no DSA or SHA-1 `ssh-rsa`,
    strict `known_hosts`, keyboard-interactive layouts bound;
  - owner dialogs: "Add musl in 0.3.0 (Recommended)" and "Keep static +
    auto-bump (Recommended)". linux-musl and the OpenSSL and libssh2
    auto-bump are 0.3.0 items for agent A, after the libssh2 PR.
  [SSH through libssh2](decisions/ssh-libssh2.md) now says OpenSSL on all
  six platforms instead of the owner's option's WinCNG, raised with the
  manager.
- From #64's review: [snapshot phase](decisions/snapshot-phase.md) lists
  every root AGENTS.md line the phase replaces (compare-registries and
  `libgit2-v` meaning "on Central", the api resolving from Central, the
  warm-up talking to Central) and says agent A's CI PR updates AGENTS.md and
  `docs/`. [SSH exec](decisions/ssh-exec.md) drops its superseded banner.
- Owner dialog on libssh2 on Windows: "OpenSSL everywhere (Recommended)",
  confirming the static OpenSSL that replaced WinCNG. It moves from the
  manager decisions to the owner decisions in
  [libgit2 build options](decisions/libgit2-build-options.md), and
  [SSH through libssh2](decisions/ssh-libssh2.md) cites the dialog instead
  of the manager.
- From #65's review: each manager decision in
  [libgit2 build options](decisions/libgit2-build-options.md) says whether it
  follows or departs from the four bindings and why, and strict
  `known_hosts` is spelled out. In the master plan, group 4's "history
  graphs" means wrapping the commit-graph writer, and JGit's `PlotWalk` is
  under what libgit2 cannot do, since libgit2 has no graph layout.
  `no-autoload-config` gives the manager's reason: a user-creatable
  `OPENSSLDIR` on Windows (the CVE-2019-1552 class), while Linux's
  root-owned `/etc/ssl` keeps autoload.
- From #67's review: DSA and SHA-1 `ssh-rsa` off departs from the four
  bindings, which inherit libssh2's defaults, to follow OpenSSH; the
  host-key override is in the future tense, through the host-key check
  callback the api adds after the libssh2 PR; `openssl-on-win32` is credited
  to libssh2-sys. Group 4's "history graphs" is renamed "commit-graph file
  writing", so it isn't counted as JGit's history-graph feature.
- Manager's decision: [#57](https://github.com/marvinformatics/libgit4j/pull/57)
  uses libgit2's deprecated filter `apply` callback and `git_buf_grow`, an
  interim exception to "deprecated aliases: won't do". After agent C's
  `libgit2/` PR generates the 91 skipped struct-field function types, the
  filter moves to the `stream` callback, a 0.3.0 row for agent C; see
  [LFS module](decisions/lfs-module.md).
- Sent upstream under "Upstream only, wait":
  [libgit2#7569](https://github.com/libgit2/libgit2/pull/7569) (renaming a
  remote with several fetch refspecs replaced only the old default one) and
  [libgit2#7570](https://github.com/libgit2/libgit2/pull/7570)
  (`git_config_set_multivar` wrote values unescaped; the root cause is in
  `config_file.c`, not rename). libgit4j keeps refusing both with
  `NOT_SUPPORTED` until a libgit2 release has them; libgit2#7568 is still
  open. Linked from the master plan and
  [upstream fixes](decisions/upstream-libgit2-fixes.md).
- From #68's review: in
  [libgit2 build options](decisions/libgit2-build-options.md), DSA off is
  already libssh2 1.11.1's default (built only with `LIBSSH2_DSA_ENABLE`,
  checked in its source and release notes), so it follows; SHA-1 `ssh-rsa`
  off departs from git2-rs (libssh2-sys), pygit2 and Rugged, which inherit
  libssh2's default that allows it. LibGit2Sharp ships no SSH, so it is not
  named. Two long lines re-wrapped.
- Group 4 progress, from the coding agents through the manager:
  [#62](https://github.com/marvinformatics/libgit4j/pull/62), in review,
  diffs hunks, lines, blobs and buffers through `Patch`, leaving libgit2's
  callback-based blob and buffer diff functions unwrapped since `Patch` gives
  the same result. [#69](https://github.com/marvinformatics/libgit4j/pull/69),
  in CI, shows a commit through new `Commit` accessors and a `git show` docs
  example (no `show()` method), documents children and the tags a branch
  reaches as compositions (libgit2 has no API for either), adds a
  commit-graph file writer, and lists JGit's `PlotWalk` under "Not
  supported". Each is now a row in the master plan's 0.3.0 table.
- New libgit2 bug: 2.0 writes SHA-256 commit-graph files with a SHA-1
  header, which git rejects; `commitGraphWriter()` refuses SHA-256 with
  `NOT_SUPPORTED`. A libgit2 fix is being prepared under "Upstream only,
  wait"; its URL is to follow. Recorded in the master plan and
  [upstream fixes](decisions/upstream-libgit2-fixes.md).
- Re-wrapped long lines left from #70.
- #62 is approved and merging after a rebase, not yet merged. Bare #69
  references in the master plan are now links.
- Commit-graph fixes sent upstream under "Upstream only, wait":
  [libgit2#7571](https://github.com/libgit2/libgit2/pull/7571) (SHA-256
  commit-graph header hash version, and a 20-byte checksum overflow when
  opening one) and [libgit2#7572](https://github.com/libgit2/libgit2/pull/7572)
  (SHA-256 pack index stride in `pack.c`, behind the `NOT_FOUND` from
  `git_commit_graph_writer_add_index_file`, and also breaking
  `git_odb_foreach` on packed SHA-256 repositories). A multi-pack-index
  (`midx.c`) fix is being prepared. `commitGraphWriter()` keeps refusing
  SHA-256. libgit4j doesn't wrap `git_odb_foreach` (it is in
  `not-wrapped.txt` on `main` and on every open branch), so nothing else
  needs a refusal now; wrapping it later needs one. Upstream CI hasn't run on
  the five libgit2 PRs yet, likely awaiting a maintainer's approval.
- Owner: "Five 5 prs on libgit2.... Damn", then dialogs "Can we group
  them?" and "Two PRs, go. Prefer that you rename/update one of the existing
  pr, less pressure in the maintainers on the other side". New rule in
  [upstream fixes](decisions/upstream-libgit2-fixes.md): group related
  upstream fixes into as few libgit2 PRs as possible, one commit and test per
  fix, extending an open PR rather than opening new ones. libgit2#7568
  becomes the SHA-256 group and #7569 the remote rename group; #7570, #7571
  and #7572 close. Links are updated once the manager confirms.
- Statuses: [#62](https://github.com/marvinformatics/libgit4j/pull/62)
  (Patch, diff hunks and lines) merged; #69 in fresh review.
  [#72](https://github.com/marvinformatics/libgit4j/pull/72), group 6 part 1,
  in review: `Submodule.sync()`, `Submodule.deinit(force)` built by hand to
  match git (libgit2 has none), update after deinit reusing `.git/modules`,
  public `Config.remove` and `removeMultivar`, `Repository.packRefs()` and a
  `PackBuilder`. Archive and name-rev come next.
- Manager's decisions: deinit refuses a submodule with an embedded `.git`
  directory with `NOT_SUPPORTED`, even with force, since deleting it would
  destroy history. gc goes under "Not supported": libgit2 can't delete loose
  objects, old packs or unreachable objects; `packRefs` and `PackBuilder`
  cover `pack-refs --all` and `repack -a` without `-d`.
- Correction to the #62 line above ("approved and merging after a rebase,
  not yet merged"): that was true when the line was written; #62 merged
  later in the same batch, as the statuses entry after it says.
- From #73's review: long prose lines re-wrapped in the master plan and
  [upstream fixes](decisions/upstream-libgit2-fixes.md); `packRefs()` moves
  to the references and refdb row, leaving `PackBuilder` (#72) on the
  object database and packing row.
- Upstream regrouping done, confirmed by the manager:
  [libgit2#7568](https://github.com/libgit2/libgit2/pull/7568) is "SHA-256
  fixes: push object-format, commit-graph, pack index and multi-pack-index"
  (four commits, the `midx.c` fix included) and
  [libgit2#7569](https://github.com/libgit2/libgit2/pull/7569) is "remote
  rename: several fetch refspecs and escaped config values" (two commits);
  #7570, #7571 and #7572 are closed, each pointing at its group. Links in
  the master plan and [upstream fixes](decisions/upstream-libgit2-fixes.md)
  move to the two groups, and the grouping rule is marked applied. Upstream
  CI shows `action_required`, held until a maintainer approves a first-time
  contributor's workflows; no maintainer was contacted.
- From #75's review: the commit-graph entry in
  [upstream fixes](decisions/upstream-libgit2-fixes.md) says three of the
  four commits of libgit2#7568, not "all three".
- Owner dialog on LFS uploads: Feign sends request bodies as one byte
  array, so uploads are read whole into memory and objects over 2 GiB can't
  be pushed. Answer: "Feign only, raise issue with feign project to
  supported streaming for large files". [LFS module](decisions/lfs-module.md)
  records that all LFS HTTP goes through Feign, uploads are held in memory,
  and objects over 2 GiB fail clearly with the limit documented; the Feign
  issue's URL is to follow.
- [#76](https://github.com/marvinformatics/libgit4j/pull/76), LFS PR 2, in
  review: the opt-in `libgit4j-lfs` module (Feign 13.19 on the JDK
  HttpClient, Gson 2.15.0, `ServiceLoader` extensions), a public `Extension`
  API with `beforePush`, credentials scoped to the operation and sent only to
  same-origin URLs, git-lfs endpoint discovery. Not supported: ssh
  `git-lfs-authenticate`, transfer adapters other than `basic`, locking,
  prune. Release wiring for lfs follows #66.
- From #78's review and #76's: in [LFS module](decisions/lfs-module.md),
  the clear error for objects over 2 GiB is the manager's addition, not the
  owner's, and #76 still has to add the size check (today `readAllBytes`
  throws `OutOfMemoryError`). #57 is merged, so the filter and pre-push hooks
  are done. #76 went back with changes requested: a hostile LFS server's
  batch response could name any local path as an oid and get that file
  uploaded. New rule: never trust server-supplied oids or paths; act only on
  the requested (oid, size) pairs and validate oids as 64 hex.
- Manager's decision on extension start: fail-closed, so calls fail rather
  than run without LFS and commit files raw; no `start()` under the class
  lock; the first failure is recorded and rethrown, not retried on every
  call.
- From #79's review: [LFS module](decisions/lfs-module.md) cites the
  manager's input on #76's review, #78 and #57 in its sources; the master
  plan's filter-move row marks #57 merged.
- Manager's SSH api decisions for agent A's PR 2, recorded in
  [SSH through libssh2](decisions/ssh-libssh2.md): default keys from the
  ssh-agent, then `~/.ssh/id_ed25519`, then `~/.ssh/id_ecdsa`, never an RSA
  key automatically (an explicit one works with SHA-2 signatures); a
  `Predicate<HostKey>` host-key check exposing `knownHost()` and only the
  SHA-256 hash, departing from git2-rs's status enum;
  `Libgit4j.setHomeDirectory`, `resetHomeDirectory` and `homeDirectory`
  over libgit2's homedir option, after pygit2's `settings.homedir`; an SSH
  password only for the original host, keys offered to any SSH host; a
  rejected host key throws `CERTIFICATE`/`SSH`, no accepted key
  `AUTH`/`SSH`.
- [#66](https://github.com/marvinformatics/libgit4j/pull/66)'s proof run, a
  throwaway PR building a `4-SNAPSHOT`
  ([#74](https://github.com/marvinformatics/libgit4j/pull/74), closed),
  passed all 27 checks, natives and offline test rows included
  ([snapshot phase](decisions/snapshot-phase.md)).
- Owner dialog on explicit RSA keys over SSH: "Allow explicit RSA
  (Recommended)": RSA works only when the caller hands one in, always with
  `rsa-sha2-256` or `rsa-sha2-512`, as OpenSSH does; the docs steer to
  ed25519. Recorded in [SSH through libssh2](decisions/ssh-libssh2.md) as the
  owner's decision, replacing the manager-only wording.
- From #80's review: the reason for the `Predicate<HostKey>` departure from
  git2-rs's status enum is now inline in the SSH page and the master plan:
  `key -> key.knownHost()` keeps libgit2's default,
  `|| pinned.equals(key.fingerprint())` trusts a pinned key, a yes/no answer
  covers every case, and the caller sees libgit2's `known_hosts` verdict.
  MD5 and SHA-1 fingerprints are left out, as OpenSSH stopped showing them by
  default in 6.8.
- [#66](https://github.com/marvinformatics/libgit4j/pull/66) merged as
  a2b990e: the [snapshot phase](decisions/snapshot-phase.md) is live on
  `main`. Agent C's bindings PR is the first libgit4j-libgit2 snapshot,
  `2.0.0-rc.1-4-SNAPSHOT`, and agent A's libssh2 PR follows at
  `2.0.0-rc.1-5-SNAPSHOT`; the master plan and
  [SSH through libssh2](decisions/ssh-libssh2.md) now expect rc.1-5 for
  libssh2.
- Correction to the #80 review entry above: before 6.8 OpenSSH showed MD5
  fingerprints by default, and 6.8 switched to SHA-256; SHA-1 was never the
  default. [SSH through libssh2](decisions/ssh-libssh2.md) and the master
  plan now say: "MD5 and SHA-1 fingerprints are left out; OpenSSH has shown
  SHA-256 by default since 6.8, replacing MD5."
- The fingerprint correction above (MD5 was OpenSSH's default before 6.8,
  never SHA-1) came from #81's review. From #83's review:
  [snapshot phase](decisions/snapshot-phase.md) cites #66 in its sources,
  and agent C's bindings PR is linked as
  [#82](https://github.com/marvinformatics/libgit4j/pull/82) in the master
  plan, the snapshot phase, [SSH through libssh2](decisions/ssh-libssh2.md)
  and [LFS module](decisions/lfs-module.md).
- [#69](https://github.com/marvinformatics/libgit4j/pull/69) merged as
  723c6a7: show a commit, children and the tags a branch reaches, and
  commit-graph file writing are done in the master plan. #72 is still open.
- From #84's review: the master plan's "API wrapped so far" gains a #69 row,
  and two long lines are re-wrapped.
- Statuses: #72's re-review came back with changes requested: deinit can
  crash the JVM on a value-less submodule config key (libgit2's regex on a
  NULL value), and it empties an uncloned submodule folder where git
  refuses. [#77](https://github.com/marvinformatics/libgit4j/pull/77),
  archive, came back with changes requested: attributes must come from the
  archived tree only, not the index or work tree. Agent B is fixing both.
- The Feign streaming issue the owner asked for already exists, so agent C
  opened none: [OpenFeign/feign#2734](https://github.com/OpenFeign/feign/issues/2734)
  (open, 51 comments) is recorded as the tracking issue in
  [LFS module](decisions/lfs-module.md), with feign#220 open since 2015 and
  Feign PRs #3360 and #3396 merged in 14.x making `Request.Body`
  streaming-ready. `docs/lfs.md` and #76's over-limit error link #2734.
- #76 now has the upload size check: an object over 2,147,483,639 bytes
  fails the push before any reference moves, with an error naming the
  object, its size, the limit and #2734.
- Correction: #76's head b689082 already has the oid trust fix (`LocalStore`
  rejects anything but 64 lowercase hex; only batch answers matching the
  requested oid and size are acted on; an IT covers a hostile path) and the
  fail-closed extension start (the first failure cached and rethrown,
  without the class lock). #76 is fixed, in re-review, not outstanding.
- From #88's review: pages keep the current state and history stays here.
  [LFS module](decisions/lfs-module.md) drops how the Feign issue was found
  and its comment count, and #76's head SHA.
- [#82](https://github.com/marvinformatics/libgit4j/pull/82), agent C's
  bindings PR, came back with changes requested: an implementation Javadoc
  on a private generator method, and a possible silent overload drop when
  widening. Agent C is fixing both.
- #76's re-review came back with changes requested; the security fixes
  passed. Must-fix: Feign's 60 s read timeout covers the whole upload, so
  any upload over 60 s fails; uploads get no total timeout or one scaled to
  size, while batch, verify and download keep 60 s. Should-fix: the LFS
  store goes in the common dir (`.git/lfs/objects`, as git-lfs), batch
  requests in chunks of 100 (git-lfs's `lfs.transfer.batchSize`), and
  `PushContext.credentialsFor`'s Javadoc must match its behaviour. Agent C
  does #82 first, then these. Recorded in
  [LFS module](decisions/lfs-module.md).
- [#72](https://github.com/marvinformatics/libgit4j/pull/72) merged as
  a13242c: submodule deinit and sync, pack references and `PackBuilder` are
  done, with a row in "API wrapped so far".
  [#85](https://github.com/marvinformatics/libgit4j/pull/85) merged as
  d46f276: the GitHub Packages repository moved to `.mvn/settings.xml`,
  which keeps Maven's origin-bound credentials and has no warning.
  [#86](https://github.com/marvinformatics/libgit4j/pull/86) merged as
  68d2e37: registry calls honour 429 `Retry-After`, bounded to 5 minutes per
  request. Both are in [snapshot phase](decisions/snapshot-phase.md).
- Statuses: #77 (archive, re-done) and
  [#87](https://github.com/marvinformatics/libgit4j/pull/87) (name-rev, a
  port of git's `name_rev`) are in review. Agent B took over group 3
  (amend, index entries, log by path) from agent A.
- #77's re-review came back with changes requested: tree entry names reach
  `Files.createDirectories` unchecked, so a `..` entry escapes the temp dir,
  and Windows-invalid names throw. Manager's decision: a tree with a `.`,
  `..` or separator-containing component is refused with `INVALID`; a name
  the host filesystem can't represent is skipped, so directory patterns
  don't match under it, and this is documented. Should-fixes: a cleanup
  failure is suppressed, never hiding the real error; a pathspec under an
  export-ignored directory succeeds as in git. Recorded in the master plan.
- [#87](https://github.com/marvinformatics/libgit4j/pull/87) merged as
  014f3e5: name-rev, a port of git 2.43's `builtin/name-rev.c`, verified
  against git across 63 objects × 9 option sets × SHA-1 and SHA-256, plus
  the six #69 follow-ups. Name-rev is done; its should-fixes move to agent
  B's group 3 PR.
- From #90's review: [snapshot phase](decisions/snapshot-phase.md) cites #85
  and #86, and [LFS module](decisions/lfs-module.md) cites the manager's
  input on #76's re-review and #88; one stub line re-wrapped.
- From #91's review: the master plan's tree-name entry now names the libgit2
  behaviour, which accepts names like `..` when reading a fetched tree and
  checks them only when building one.
- Stale master-plan rows fixed:
  [#59](https://github.com/marvinformatics/libgit4j/pull/59) (6451d5f)
  merged trees, walking them, files and their modes at a commit;
  [#56](https://github.com/marvinformatics/libgit4j/pull/56) (e249c6b)
  merged remotes list, remove and re-URL, fetch with prune, and pull;
  [#50](https://github.com/marvinformatics/libgit4j/pull/50) (14ed19f)
  merged the `AUTH` mapping. "Apply a patch" stays planned: #62's `Patch`
  only reads diffs, and `git_apply` and `git_apply_to_tree` are still in
  `not-wrapped.txt` on `main`.
- Owner dialog on musl tests: "Allow Alpine for musl only (Recommended)":
  the two musl test rows run the full test suite in an Alpine container
  pinned by digest on a stock ubuntu runner, since GitHub has no Alpine
  runner; every other row stays vanilla. Recorded as the owner's narrow
  exception in [vanilla runners](decisions/vanilla-runners.md), with the
  musl rows in [libgit2 build options](decisions/libgit2-build-options.md)
  and the master plan.
- [#89](https://github.com/marvinformatics/libgit4j/pull/89) (CI
  `registry_curl` follow-ups) merged.
- From #92's review: "API wrapped so far" gains rows for #56, #59 and #62;
  the per-area rows credit them; the tree-name entry says #77, still open,
  implements the rule.
- [#82](https://github.com/marvinformatics/libgit4j/pull/82) merged as
  eb87b0f: bindings for all 91 struct-field function types, putting `main`
  on `2.0.0-rc.1-4-SNAPSHOT`. Its own Main run (48979055974) was cancelled;
  the first deploy came from #93's Main run 48979120459 on c609f4f, which
  put libgit4j-libgit2 `2.0.0-rc.1-4-SNAPSHOT` and libgit4j-api
  `0.3.0-SNAPSHOT` on GitHub Packages, verified by a consumer with an empty
  `~/.m2`. The libssh2 PR is next, at
  `2.0.0-rc.1-5-SNAPSHOT`. Agent C's next work: #76's changes and the
  filter's move to the `stream` callback.
- From #93's review: the Alpine rows are the owner's one exception to
  vanilla runners for test rows; the native build's manylinux container is
  an earlier exception, and musllinux joins it under the same 0.3.0 item;
  the dialog is in the sources of
  [libgit2 build options](decisions/libgit2-build-options.md) and the master
  plan.
- [#96](https://github.com/marvinformatics/libgit4j/pull/96), agent A's
  libssh2 PR 1, is open at `2.0.0-rc.1-5-SNAPSHOT`, with CI running.
- From #94's review: [vanilla runners](decisions/vanilla-runners.md) and
  [conflicts.md](conflicts.md) name the planned musllinux container next to
  manylinux; two long lines re-wrapped.
- From #97's review: pages say "open" rather than "CI running", leaving
  transient states to this log; #96 joins
  [snapshot phase](decisions/snapshot-phase.md)'s sources. Manager's rule:
  past log entries are never re-wrapped, only new ones wrapped; recorded in
  [brain/AGENTS.md](AGENTS.md).
- #76's round-4 review came back with changes requested. Must-fix: a
  19-digit pointer size overflows `Long` and breaks every clean, smudge and
  pre-push; it is treated as a non-pointer, as git-lfs does. Two small
  fixes stay in #76. Manager's decision: an LFS follow-up PR before 0.3.0
  batches downloads with a cached client per operation, and skips the
  pre-push walk when no pushed `.gitattributes` mentions `filter=lfs`.
- [#95](https://github.com/marvinformatics/libgit4j/pull/95) (group 3)
  merged as d6ecac1: `Commit.amend`, inspecting and updating index entries,
  and log limited to paths, a port of git's history simplification. Its
  should-fixes go to an agent B follow-up PR.
- Manager's reassignment: group 5 (apply a patch, signed commits and
  verification) and interactive rebase move from agent A to agent B. Agent
  A keeps libssh2 #96, SSH PR 2, musl and the OpenSSL and libssh2
  auto-bump.
- The four earlier #76 items (upload timeout, the store in the common dir,
  batches of 100, `credentialsFor`'s Javadoc) were fixed in round 2 and
  checked with their ITs in round 3, where they passed review.
  [LFS module](decisions/lfs-module.md) lists them as passed and leaves
  only round 4's still to fix.
- [#77](https://github.com/marvinformatics/libgit4j/pull/77) merged as
  c3841d3: archive (tar, tgz, zip) matching git byte for byte, attributes
  from the archived tree only, unsafe tree names refused with `INVALID`,
  and names the host can't hold given no directory. Correction to a
  manager claim: Git for Windows does not archive an `a:b` tree, it
  refuses it; libgit4j archives it on every platform.
- Manager's decision: an agent B archive follow-up PR before 0.3.0 adds
  ZIP64 (git parity since 2.8), streams blobs over 2 GiB, cleans up on
  `Error` too, uses `git_attr_options_init`, and treats Windows reserved
  names as unrepresentable.
- [#100](https://github.com/marvinformatics/libgit4j/pull/100), #95's
  follow-ups, is open. Agent B has started group 5 with apply.
- Statuses: [#100](https://github.com/marvinformatics/libgit4j/pull/100)
  (#95's follow-ups) is in review;
  [#101](https://github.com/marvinformatics/libgit4j/pull/101) (apply),
  [#102](https://github.com/marvinformatics/libgit4j/pull/102) (archive
  follow-ups: ZIP64 byte for byte with git, blobs over 2 GiB in chunks,
  `core.bigFileThreshold` streaming, `Config.getLong`) and
  [#103](https://github.com/marvinformatics/libgit4j/pull/103) (signed
  commits) are open.
- Manager's decision on #103: the signature header defaults to the object
  format, `gpgsig` or `gpgsig-sha256`, as git does. It departs from
  libgit2's and git2-rs's `gpgsig` default, because with that a SHA-256
  commit fails `git verify-commit`. No keys in the library; tests use
  ed25519 SSH signing.
- Manager's decision on interactive rebase: squash and fixup through
  `git_rebase_options.commit_create_cb`, reword and edit through existing
  calls; no reorder, drop or exec. Agent B is on it.
- #76's round-4 fixes (the pointer-size overflow and two small fixes) are
  pushed, re-review pending.
- From #104's review: the tree-name entry says libgit4j archives a name the
  host filesystem can't hold without creating a directory for it, rather
  than skipping it; one line re-wrapped.
- [#100](https://github.com/marvinformatics/libgit4j/pull/100) merged as
  f930d6f, #95's follow-ups: hidden tags peeled, `insertWalk` refusing
  path-limited walks, index stage checks, and the glob guard tests. Its
  should-fixes go into agent B's interactive-rebase PR.
- [#101](https://github.com/marvinformatics/libgit4j/pull/101) merged as
  01c592a, apply a patch: `Repository.diffFromBuffer`, `apply(WORK_TREE|INDEX|BOTH)`,
  `applyToTree` and `ApplyOptions.check`, tested against `git apply`,
  `--cached`, `--index` and `--check` on SHA-1 and SHA-256. No `--reject`,
  `--3way` or hunk callbacks. Apply is done.
- #76's round-4 fixes are pushed (0c9faf3), now in round-5 review. Agent
  C's macOS CI also found that pre-push offered pointers the remote already
  had; it now marks the remote tips' trees and blobs as seen, as
  `git rev-list --objects new ^old` does.
- [#99](https://github.com/marvinformatics/libgit4j/pull/99) is open,
  stacked on #76: the filter moves to libgit2's `stream` callback. Input
  spills to a temp file past 1 MiB, output goes out in 64 KiB chunks, the
  deprecated `apply` callback and `git_buf_grow` are gone, and the public
  API is unchanged.
- [#105](https://github.com/marvinformatics/libgit4j/pull/105) is open:
  interactive rebase (squash, fixup, reword, edit) plus the #100 and #101
  follow-ups. The generator PR is prepared at `7-SNAPSHOT` and waits for
  musl.
- [#76](https://github.com/marvinformatics/libgit4j/pull/76), the LFS
  module and the api's `Extension` SPI, passed its round-5 review and
  merged as 9688938. Still open: #99 (the stream switch), the LFS follow-up (batched
  downloads, the pre-push skip, `Index.entry`, and three should-fixes:
  `register()`'s Javadoc, no `href` in exceptions, the `ServiceLoader`
  class loader), and the release wiring.
- The generator PR, at `2.0.0-rc.1-7-SNAPSHOT` after musl, is now a row in
  the master plan's `libgit2/` order, next to the libssh2 and musl rows.
- From #106's review: [LFS module](decisions/lfs-module.md)'s "Still open"
  calls the first bullet "filter streaming", puts the #66 link in the
  release-wiring bullet and drops the duplicate paragraph; #99 and the
  manager's input on #76's round-5 review join its sources; one master-plan
  line re-wrapped.
- The generator PR is agent C's and carries #82's review fixes:
  `mode_t`-style platform-width parameters widened even in single-family
  builds, `group()` and `widest()` renamed to `widthErasedKey()` and
  `widenInto()`, and a `Git2GeneratorTest` unit test.
- [#102](https://github.com/marvinformatics/libgit4j/pull/102) merged as
  c9e4a4a: ZIP64 byte for byte with git, blobs over 2 GiB in chunks,
  `core.bigFileThreshold` streaming and `Config.getLong`. The archive
  follow-up is done. Its should-fixes go into #105: only Windows
  device-name errors count as unrepresentable, and other IO errors fail.
- [#96](https://github.com/marvinformatics/libgit4j/pull/96) merged as
  c9730d5: libssh2 1.11.1 on static OpenSSL 3.5.10 on all six platforms, and `main`
  is on `2.0.0-rc.1-5-SNAPSHOT`. Windows now reports Negotiate (SSPI),
  because the old flag that turned it off was removed. `main`'s api has no
  working SSH until agent A's SSH key PR lands next, which was accepted.
  Musl (`6-SNAPSHOT`) and then the generator (`7-SNAPSHOT`) follow.
- Manager's decision, revising its earlier one: LFS smudge keeps per-file
  downloads through one shared HTTP client, with no batching and no client
  cache. Every `LfsClient` already shares one static Feign `Http2Client`
  (one JDK `HttpClient`, connections reused), so a cache would save only
  building the proxy, and would need credentials on every call and an
  end-of-operation point libgit2 doesn't give a filter. libgit2 runs the
  filter one file at a time and never gives it the operation's file set;
  git-lfs batches only through the filter-process delay capability, which
  libgit2 lacks; JGit also downloads per object; guessing the set would
  download files the checkout doesn't need.
- Open: [#107](https://github.com/marvinformatics/libgit4j/pull/107), LFS
  release wiring (lfs joins the snapshot deploy and release through a
  reusable `release-artifact.yml`), and
  [#108](https://github.com/marvinformatics/libgit4j/pull/108), the LFS
  follow-up (`Index.entry` for `.lfsconfig`, the pre-push skip when no
  `filter=lfs` exists anywhere, the round-5 should-fixes, `href`s restricted
  to absolute `http(s)`).
- #96's snapshot deployed: libgit4j-libgit2 `2.0.0-rc.1-5-SNAPSHOT` is on
  GitHub Packages (build `2.0.0-rc.1-5-20261212.165923-1`, Main run
  48993098998).
- [#107](https://github.com/marvinformatics/libgit4j/pull/107) merged as
  cff189b: libgit4j-lfs joins the snapshot deploy and the release through
  `release-artifact.yml`. Its follow-up is
  [#109](https://github.com/marvinformatics/libgit4j/pull/109).
- [#103](https://github.com/marvinformatics/libgit4j/pull/103) merged as
  f81135b: commit signing. `commitCreateBuffer`, `commitSigned` with the
  `gpgsig` or `gpgsig-sha256` header by object format, and
  `extractSignature`; no keys in the library. Its should-fixes go to agent
  B's follow-up PR.
- Agent A opened [#110](https://github.com/marvinformatics/libgit4j/pull/110)
  (the SSH key API) and
  [#111](https://github.com/marvinformatics/libgit4j/pull/111) (musl at
  `6-SNAPSHOT`).
- #99 and #108 came back with changes requested again. #99 must close after
  a failed write. #108's pre-push skip missed the work tree's and the
  index's `.gitattributes`, and deduplicated blobs before the name check.
  Manager's decision: if the fix is not modest, drop the skip and always
  walk.
- Owner: "I would like to fold Index into  Reposity / And simplify the api
  to allow commands to be given straight repo. / Can you make me a proposal
  for that?!" It may conflict with root AGENTS.md's git2-rs-shaped core, so
  it is open in [conflicts.md](conflicts.md). The manager is writing the
  proposal and asking the owner in a dialog; pending.
- Owner dialogs on the Index request: "Separate Git facade" (`new
  Git(repo).add(".").commit(...).push()`, JGit-porcelain style, keeping
  `Repository` from growing) and "Overload constructor. User might just use
  whatever is on environment or set details." `Index` stays a class and
  `Repository` keeps its git2-rs core, so the conflict with root AGENTS.md
  resolves without a rule change. `new Git(repository)` takes identity and
  signing from the environment (the signing part is the manager's
  reading); overloads take a `Signature` and a `Signer`. New
  [Git facade](decisions/git-facade.md) page and master-plan row, agent B,
  after #105 and the signing follow-up.
- Owner: "Maybe constructor methods.", refining "Overload constructor". The
  [Git facade](decisions/git-facade.md) uses static factory methods with a
  private constructor: `Git.of(repo)` takes the environment's identity and
  signing; `Git.of(repo, identity)` and `Git.of(repo, identity, signer)`
  set them; `Git.open(path)` and `Git.clone(url, dir)` own the repository
  they create. Immutable withers (`withIdentity`, `withSigner`), if needed,
  are the manager's choice.
- Correction to the #96 deploy entry above: Main run 48993098998 deployed
  only libgit4j-libgit2 `2.0.0-rc.1-5-SNAPSHOT`. Its libgit4j-api snapshot
  deploy failed on a Maven Central 429, the deploy job resolving
  `maven-source-plugin` from Central. Agent A is fixing the mechanism; the
  run that deploys the api snapshot is recorded once confirmed.
- Correction to the #106-review entry above: the release-wiring bullet in
  [LFS module](decisions/lfs-module.md) no longer carries the #66 link; it
  now names #107 and #109.
- From #112's review: #96 joins
  [libgit2 build options](decisions/libgit2-build-options.md)'s sources.
- Owner, on the Git facade: "I was thinking an api like this: var git =
  Git.local(); or var git =
  Git.builder().withIdentity(...).withSigner(...).withConfigs(...).build();
  …", with no-argument methods acting as builders until `call()`, and "I
  would like this for most commands available on git… start there" with
  the top 20. It supersedes the `Git.of(...)` factories, the withers and
  the environment-signing reading in
  [Git facade](decisions/git-facade.md), kept in its Replaced section.
  `Git.local()` takes the environment's context; `Git.builder()` sets it;
  `.open(path)` and `.clone(url)` return the `AutoCloseable`
  repository-bound object; argument forms run at once, and so does the
  owner's no-argument `addAll()`. Which environment settings drive signing
  for `Git.local()` stays open. Agent B builds it in batches; the
  master-plan row lists the first, the manager's pick from "top 20".
- Manager: Main run 49001117778 (cff189b, #107) deployed libgit4j-api
  `0.3.0-SNAPSHOT` build 7 (`20261212.173129`) and libgit4j-lfs
  `0.3.0-SNAPSHOT` build 1 (`20261212.173142`, its first) to GitHub
  Packages, answering the open question in the 48993098998 correction
  above. It still resolved the release plugins from Central; #114 fixes
  that. Recorded in [snapshot phase](decisions/snapshot-phase.md).
- Owner: "for each command, return a result type that hold the git command
  string that would be executed and the text output for that", with a
  pretty `toString()`, detail accessors and broad-brush output, leaving
  one type or one per command open. Manager's choice, open to the owner's
  override: a common `GitResult` interface (`command()`, `output()`,
  `toString()` as `$ command` then the output), a typed record per command
  (`CommitResult`, `PushResult`, `StatusResult`, `LogResult`…), and no
  secrets in either. Recorded in [Git facade](decisions/git-facade.md) and
  the master-plan row.
- Owner, on the Git facade: "awesome, that looks gold. Let's make that the
  main public API we will present on the documentation, with possibility
  to dig into internals using repo().index() and all the schenanigans you
  did before." [Git facade](decisions/git-facade.md), retitled, records
  the facade as the main public API that `docs/` presents first, with the
  git2-rs layer kept and reached through `session.repo()`. Agent B adds
  the matching line to the root AGENTS.md API rules in facade PR 1; the
  master-plan row says so.
- From #117's review: the master-plan facade row labels "each command
  returns its own `GitResult` record" as the manager's choice. The
  `Git.of` reversal stays out of [conflicts.md](conflicts.md) by the
  manager's decision: "Maybe constructor methods." was tentative, and the
  `Git.of` shape was the manager's reading of it.
- From #118's review: [Git facade](decisions/git-facade.md) says the
  front-door line goes into the root AGENTS.md alongside the git2-rs rule,
  whose wording stays as it is.
- Owner, on the Git facade: "Now that I though a bit more, both local()
  and builder() return a GitBuilder. local() just has a lot populated. And
  both open and clone methods operate like a build method".
  [Git facade](decisions/git-facade.md) drops the context object and
  `build()`: `GitBuilder`'s `open`, `init` and `clone` are the terminal
  build methods returning the `AutoCloseable` repository-bound object. The
  manager's choices: that object is named `Git`, `clone` takes a
  `CloneOptions` parameter, and `GitBuilder` is reusable. The context shape
  moves to the page's Replaced section; the master-plan row follows.
- From #119's review: [Git facade](decisions/git-facade.md) and the
  master-plan row label `init(path)` as a third terminal method, and
  `builder()` starting empty, as the manager's choices; the owner named
  only `open` and `clone`. A code span split across lines in the Replaced
  section is joined.
- Dropping `build()` stays out of [conflicts.md](conflicts.md): the owner
  refined their own sketch in a follow-up thought, so no order conflicts.
- Owner: "Push is a tricky command for us, it shouldn't need arguments",
  then "push(), fetch() and pull() all like addAll()".
  [Git facade](decisions/git-facade.md): `git.push()`, `git.fetch()` and
  `git.pull()` run at once with no arguments, the owner's exceptions to
  no-argument builders like `addAll()`; advanced settings go through
  argument forms such as `push(options)`. The manager's choices:
  `withCredentials` on `GitBuilder`; credentials remembered from the clone
  and used by every network command; held only in memory, never written to
  config, dropped on `close()`; SSH defaults and no HTTPS credentials for
  an `open(path)` without them; `push.default=simple` targeting. The
  master-plan row follows.
- Manager's choices for the [Git facade](decisions/git-facade.md): a `Git`
  from `Git.local()` without `withCredentials` falls back to git's
  credential helper for HTTPS, as the git CLI does, so an opened HTTPS
  clone pushes with zero config. It is a deliberate deviation: git2-rs,
  LibGit2Sharp, pygit2 and Rugged offer a helper only as an opt-in, which
  is what `Git.builder()` does. The helper is read only from global and
  system config, never from a repository's `.git/config`, so an untrusted
  checkout can't run a command through `credential.helper`. This refines the entry above, where an
  `open(path)` without credentials had none for HTTPS. `pull()` follows
  `pull.rebase` and `pull.ff`; unset, it fast-forwards or fails clearly on
  divergent branches, as modern git does. From #120's review, the page's
  Replaced section notes that the sketch's `git.push().call()` gave way to
  push, fetch and pull running at once.
- Manager: facade PR 1 is #116, open and stacked on #105. It adds the
  front-door line to the root AGENTS.md and updates the README and
  `docs/` (`index.md`, `examples.md`, `planned-api.md`,
  `coming-from-jgit.md`). [Git facade](decisions/git-facade.md) gains a
  "Where applied" line. The master-plan row's status becomes open (#116),
  stacked on #105, agent B, in batches; "after the signing follow-up" is
  dropped.
- From #121's review, the [Git facade](decisions/git-facade.md)'s
  credential helper is read from the global (including XDG), system and
  ProgramData config levels, never local or worktree. A `clone` through
  `Git.local()` without credentials uses it too; `Git.builder()` opts in
  with `withCredentialHelper()`, the manager's choice. The over-long line
  in the #121 entry above stays as merged.
- Owner: "Are documentation and examples oriented to new Git API? Must
  also include advanced docs that exposes repo, index and all
  complications/complexity". [Git facade](decisions/git-facade.md):
  `docs/examples.md` is facade-only; a new `docs/advanced.md` covers the
  Repository API through `git.repo()`, covering `Index` versus in-memory
  indexes, handle ownership and `close()`, one `Repository` per thread,
  `TreeBuilder`, low-level and signed commits, callbacks, SHA-256 limits
  and errors. Agent B does it in #116 or a docs PR right after it; #116's
  "Going deeper" sections in `docs/examples.md` move there.
- Owner dialog, on the ~34-minute PR build: "Full suite on main only. But
  broken main should reject merges." New
  [full suite on main](decisions/full-suite-on-main.md) records the
  manager's design: Linux PR rows stay full, Windows and macOS PR rows run
  tagged platform-sensitive tests, `main` runs everything, and a required
  PR job checks the latest completed Main run, ignoring cancelled ones;
  while `main` is red, PRs run the full suite everywhere. Agent A, after
  #110 and #111; a master-plan row and an index link follow.
- Owner: "Enable parallel tests and threads on maven modules".
  [Full suite on main](decisions/full-suite-on-main.md) adds: Maven builds
  modules in parallel (`-T` in `.mvn/maven.config`), and JUnit runs tests
  concurrently in every module, with shared state fixed through per-test
  resources or `@ResourceLock`/`@Isolated`, never retries or disabling.
  Agent A does it together with the CI speed-up; the master-plan row
  follows.
- Owner: "Make faster build top priority." Agent A does the CI speed-up
  and parallel tests before anything else
  ([full suite on main](decisions/full-suite-on-main.md)); #110 and #111
  wait, and their master-plan rows say so.
- Correction to the full-suite entry above: its master-plan row and index
  link landed in #123, not later.
- From #123's review: [full suite on main](decisions/full-suite-on-main.md)
  explains its departure from a literal "broken main should reject
  merges", the manager's reading.
- Owner: "Ok, 2 minutes it's your goal on PRs." The faster-build target
  in [full suite on main](decisions/full-suite-on-main.md) and its
  master-plan row: every PR row finishes in about 2 minutes.
- From #124's review: [full suite on main](decisions/full-suite-on-main.md)
  is retitled "Full suite on main, platform-sensitive subset on PRs, red
  main gates PRs through the full suite", with its index link. It quotes
  the target as given, "2 minutes it's your goal on PRs", and marks "per
  PR row, excluding runner queueing" as the manager's reading. It records
  that the manager explained the softened red-main gate to the owner on
  2026-12-12 (a literal block would also stop the fix PR; a strict block
  with admin bypass was on offer); that the owner did not override it is
  the manager's reading, as their next message set the 2-minute goal.
- Manager: #105 merged as 1c59b0a. Interactive rebase squash and fixup
  through `commit_create_cb`, in the work tree and in memory; fixup keeps
  `#` lines and squash honours `core.commentChar`; after a squash, notes
  are copied to the replaced commit, a documented limitation. It carries
  the archive and apply follow-ups and the GitCli test config
  (`maintenance.auto=false`, `gc.auto=0`). The master-plan row is done;
  facade #116 now targets `main`, so [Git facade](decisions/git-facade.md)
  and its row drop "stacked on #105".
- Owner: "Can we run warm up and build in the same runner?" The manager
  took it as a go-ahead, recorded in
  [full suite on main](decisions/full-suite-on-main.md) and its
  master-plan row: the warm-up jobs go, each test row fills its own cache
  and then builds offline, and on `main` one row per cache key saves it.
  The root AGENTS.md's "only the warm-up talks to Maven Central" becomes
  "only a row's cache-fill step does". The reason: a macOS row today waits
  for a runner twice. Agent A, in the first speed-up PR;
  [CI and caching](concepts/ci-and-caching.md) changes once it lands.
- Owner dialog confirming it: "Yes, same runner (Recommended)". It
  replaces the root AGENTS.md rule "only the warm-up resolves from Maven
  Central and GitHub Packages" with "only a job's cache-fill step talks to
  Maven Central and GitHub Packages"; the "less then 10 seconds on a
  follow up" order now applies to that step on a warm cache. Deploy and
  release jobs fill their own cache the same way, then build offline.
  Agent A does it in #125. The page gains a Replaced section, and
  [vanilla runners](decisions/vanilla-runners.md) links to it.
- Manager: #109 merged as f8e2be9: a tag without a module's pom publishes
  nothing for that artifact, `packages: read` is dropped, docs updated.
  #108 merged as 02771be: `.lfsconfig` from the index entry, then `HEAD`;
  `href`s absolute `http(s)` and never echoed; `Extensions` through
  `Extension.class`'s loader; the pre-push skip dropped, so a push always
  walks (the manager's rule); smudge per file through one shared client.
  #99 merged as fec2d08: filters stream through `git_writestream`,
  spilling to an owner-only temp file past 1 MiB; a failed write closes
  the next stream once and keeps the error; nothing runs on truncated
  input. That completes the LFS module's planned work, apart from a small
  follow-up PR from agent C (should-fixes, test tightening).
  [LFS module](decisions/lfs-module.md) and the master-plan rows follow.
- Owner: "On PRs that don't change the libgit2 library, build one Ubuntu
  only". It replaces the manager's platform-sensitive subset on Windows
  and macOS PR rows: a PR that changes nothing under `libgit2/` runs only
  linux-x86_64 (`ubuntu-24.04`) with the full suite, a PR touching
  `libgit2/` runs every row, and `main` runs everything. The red-main gate
  stays, the manager's reading: while `main` is red a PR runs every row.
  Agent A reworks #127. [Full suite on main](decisions/full-suite-on-main.md)
  is retitled, with its index link and master-plan row.
- Correction to the first warm-up entry above ("Can we run warm up and
  build in the same runner?"): its "test row" means "job", deploy and
  release jobs included.
- From #128's review: the "Where applied" line in
  [Git facade](decisions/git-facade.md) is re-wrapped.
- Owner dialog, settling #130's review: when `main` is red, "Fail, admin
  bypass" (not "Run every row (Recommended)"): the required `ci` check
  fails on every PR, and only the fix PR merges, with admin bypass. PRs
  touching `libgit2/` run "Full suite (Recommended)" on every row. The
  manager reads a PR that takes the light path as skipping the gate,
  since it can't break or fix `main`. [Full suite on main](decisions/full-suite-on-main.md)
  is retitled "Full suite on main, one Ubuntu row on PRs, red main fails
  every PR", its gate is one statement, and the every-row-while-red
  reading moves to Replaced; the index link and master-plan row follow.
  Agent A implements it in #127, updating the root AGENTS.md's merge
  exception.
- From #131's review: the gate skip names the light path (only `.md`
  files, not `docs/examples.md`, nothing under `libgit2/`) and links
  [light build for markdown-only PRs](decisions/light-ci-for-docs-only.md);
  the gate's detection (a required job on the latest completed Main run,
  cancelled runs ignored) is marked as the manager's reading; the
  same-runner item leaves the manager's list as the owner's decision.
  [conflicts.md](conflicts.md) gains a resolved entry, green CI to merge
  versus "Fail, admin bypass", linked from
  [protect main](decisions/protect-main.md).
- Owner dialog, on exempting docs-only PRs from the red-main gate: "Except
  docs and brain only prs". The light-path exemption in
  [full suite on main](decisions/full-suite-on-main.md), its master-plan
  row and [conflicts.md](conflicts.md) is now the owner's decision, no
  longer the manager's reading.
- From #131's review: the [conflicts.md](conflicts.md) resolution says
  "while `main` is red" and leaves detection to the decision page; the
  protect-main side is labelled as the ruleset's description, not the
  owner's words; the wording is "the required `ci` check fails on every
  PR; only the fix PR is merged, with admin bypass".
- Manager: #129 merged as bfe5dbc: `FilterRegistration`'s upcalls are
  final, unknown streams set a filter error, and the `LfsIT` assertions
  are tightened. A tiny follow-up from agent C is pending.
  [LFS module](decisions/lfs-module.md) and its rows follow.
- Manager: facade #116 is open, and the docs PR #122 is stacked on it.
  [Git facade](decisions/git-facade.md) and the facade row name #122.
- From #133's review: the facade row's docs note reads "in #122, stacked
  on #116", and the [conflicts.md](conflicts.md) resolution spells out the
  light path after docs-only and brain-only PRs.
- #116's review came back CHANGES REQUESTED. #116 had reworded the root
  AGENTS.md's git2-rs API rule, against
  [Git facade](decisions/git-facade.md); agent B restores it. Agent B also
  fixes `rm` of a file already deleted from the work tree, git-boolean
  parsing of `pull.ff` and `pull.rebase`, `+` refspecs, `rm` of a
  directory needing `recursive()`, compare-and-swap ref updates in commit
  and pull, a backend leak, and two docs lines. No decision changes.
- Owner: "Do PR speed up first". The CI speed-up PRs merge in order, #125,
  #126, then #127, before #116, #110 and #111.
  [Full suite on main](decisions/full-suite-on-main.md) and the faster-build
  and facade master-plan rows say so.
- Manager: #126 merged as 71b7bb6 (fast-import fixtures), then #125 as
  6759b43: parallel JUnit with process-wide tests in small `@Isolated`
  classes and named locks for the filter-temp and "shout" filter cases; no
  warm-up jobs, `setup-build` restoring the cache and filling a miss as
  each job's first step, then `-o`; on `main` one row per cache family
  saves (linux and macos by their x86_64 rows, windows-x86_64,
  windows-aarch64), plus each libgit2 native key per classifier; `GitHttpBackend`
  waits for every backend and refuses late requests with 503; no Maven
  `-T`, since the reactor is a chain (measured).
  [CI and caching](concepts/ci-and-caching.md) drops the warm-up jobs,
  `cache: require`, the pack artifacts and "ci needs the warm-up". The
  faster-build row has #125 and #126 done, #127 next.
- Owner dialog, on #125 leaving Maven `-T` off against "Enable parallel
  tests and threads on maven modules": "Keep -T off (Recommended)". The
  modules form a chain, so `-T` measured no gain; it can be turned on if
  independent modules appear. [Full suite on main](decisions/full-suite-on-main.md)
  and the faster-build row record it as the owner's decision.
- Owner, following up: "Wait, on maven 4 don't build parelalize pet
  phase?" Agent A is measuring Maven 4's concurrent builder (`-b
  concurrent`, per-phase scheduling); the `-T` off decision is pending
  that measurement and may change.
- Manager: #127 merged as 31ce2a1. Non-libgit2 PRs run linux-x86_64 only
  with the full suite; libgit2 PRs and `main` run every row; the strict
  red-main gate is in `ci`, light-path PRs exempt, with the root AGENTS.md
  merge exception. Measured with a warm cache: the linux row 1:09, the PR
  1:38 wall clock, under the owner's 2 minutes. The manager's reading for
  agent A's follow-up gate PR: "red" means Main's `build / ci` test result
  failed, not a deploy or publish failure or a macOS row cancelled without
  a runner; the merger confirms `main`'s latest finished tests are green
  before merging, since the gate runs only at PR CI time.
  [Full suite on main](decisions/full-suite-on-main.md) and the
  faster-build row follow: #125, #126 and #127 done, the gate follow-up
  and the concurrent-builder measurement pending. Next to merge: #116,
  then #110 and #111.
- From #134's review: cache saves are one row per cache family (linux and
  macos, each by its x86_64 row, windows-x86_64, windows-aarch64), fixed
  in [CI and caching](concepts/ci-and-caching.md),
  [full suite on main](decisions/full-suite-on-main.md) and the #125
  entry above, which is not yet merged. CI and caching's workflow table
  and Gate section describe #127's row selection, `ci` needing `changes`,
  `brain`, the rows and `test`, and the red-main step with the light-path
  exemption; the master-plan cache row drops the pack artifacts.
- Manager: #132 merged as 1d488ed, agent C's tiny LFS follow-up: a failed
  stream setup no longer escapes the upcall, and the unknown-stream
  message is tested. LFS for 0.3.0 is complete; only the generator PR
  waits, for #111. [LFS module](decisions/lfs-module.md) and its rows
  follow.
- Correction to the "From #134's review" entry above: "not yet merged"
  means the #125 entry was corrected in place before #134 merged.
- From #134's review: [CI and caching](concepts/ci-and-caching.md) quotes
  "Yes, same runner (Recommended)" in full, re-wraps two long lines, and
  says the rows are picked by whether the api's libgit4j-libgit2 version
  is already published, which in practice means the PR leaves `libgit2/`
  alone.
- Manager: #116, the Git facade's PR 1, merged as 6a1b906 after five
  review rounds: `GitBuilder` (`local` and `builder`), `Git` with add,
  addAll, commit, rm, status, push, fetch, pull and submoduleUpdate, typed
  `GitResult` records, credentials given once; facade commands reread the
  index from disk like git; pull anonymizes the URL in `MERGE_MSG`; push
  follows simple mode (short names resolve tags before branches, a
  commit-id source is refused); commit takes `index.lock` first; the root
  AGENTS.md front-door line. The docs split #122 follows with two
  should-fixes folded in; PR 2 (log, diff, show, branch, checkout/switch,
  restore, reset, tag) and PR 3 come after the credential-helper
  follow-up. [Git facade](decisions/git-facade.md) and the facade row
  follow.
- Correction to the #116 entry above: push follows simple mode; short
  names are looked up the way git does (tags before branches); unlike
  git, a commit id or revision expression is refused as a source.
  [Git facade](decisions/git-facade.md) says so.
- From #136's review: [CI and caching](concepts/ci-and-caching.md) says
  `ci` needs `changes` (which detects the light path), `brain`, `rows`
  (which picks the rows) and `test`.
- Manager: #122, the docs split, merged as 0c44e40, with two should-fixes
  from #116 folded in. #137 merged as e62c1e2: docs follow-ups (a runnable
  introduction, local push examples, a pull pointer, a handle-closing
  example), and `docs/introduction.md` and `docs/advanced.md` now take
  the full build alongside `docs/examples.md`, because `DocsExamplesTest`
  checks all three. The manager's reading: it keeps the owner's rule that
  only pages that can't break the build skip it. The light-path
  definition names the three pages in
  [light build for markdown-only PRs](decisions/light-ci-for-docs-only.md),
  [full suite on main](decisions/full-suite-on-main.md),
  [conflicts.md](conflicts.md), the master plan,
  [CI and caching](concepts/ci-and-caching.md),
  [testing](concepts/testing.md) and the [brain schema](AGENTS.md).
  [Git facade](decisions/git-facade.md) and the facade row record both.
- Manager: agent A measured on Maven 4.0.0-rc-7. The default builder and
  `-T 1C` are equal, about 29 s locally and 59 s against 61 s on 4 CPUs;
  the ITs module takes 75 to 80% of the wall time and depends on api.
  `-b concurrent` skips testCompile, surefire and failsafe on
  `clean install` while reporting BUILD SUCCESS, and with `verify` installs
  without jars. The owner's "Keep -T off" stands and is no longer pending
  ([full suite on main](decisions/full-suite-on-main.md), the faster-build
  row, [CI and caching](concepts/ci-and-caching.md)). The gate follow-up
  is #135, open.
- Manager's decisions for facade PR 2 (agent B, `api/facade-history`),
  applying the owner's "Methods without args on git will act like a
  builder, and only do anything after `call()`": every no-argument
  builder ends in `call()`, with modes as flags mirroring git's
  (`tag().delete().name(n).call()`, `branch().list().call()`) and INVALID
  for contradictory settings; shortcuts with arguments run at once
  (`tag(name)`, `branch(name)`, `checkout(rev)`, `restore(paths)`,
  `reset(rev, type)`, `show(rev)`); the method is `checkout` because
  `switch` is a Java keyword, and results report `git switch` where git
  would. Commands: log, show, diff, tag, branch, checkout, restore, reset.
  The credential-helper follow-up is #139, open: `git credential fill`,
  needing git on the `PATH`, with an approve and reject follow-up planned.
  [Git facade](decisions/git-facade.md) and the facade row follow.
- Manager's readings within the owner's "Fail, admin bypass", refined in
  #135 (open): "red" means the latest finished, non-cancelled Main run's
  tests failed (its `build / ci` check isn't success and a test row failed
  or was skipped), not a failed deploy or publish job or a macOS row
  cancelled before any step ran; a Main run in progress for the PR's base
  only adds a notice; an API failure or a run with no recognisable test
  jobs fails the gate closed; the merger checks `main`'s latest finished
  tests before every merge, since the gate runs only at PR CI time.
  [Full suite on main](decisions/full-suite-on-main.md), the faster-build
  row and [CI and caching](concepts/ci-and-caching.md) follow.
- Manager: #139 merged as 0ed7119, the credential helper through
  `git credential fill` (git on the `PATH`), non-interactive with
  `GCM_INTERACTIVE=never` and `GCM_GUI_PROMPT=false` (the macOS keychain
  and libsecret may still prompt); interruptible, credentials counted per
  origin, and `withFetchOptions` keeping given credentials in either
  order, a gap found as the first consumer moved to the facade. Approve
  and reject are planned. The first consumer now uses `Git.builder()`.
  #141, facade PR 2, is open: log, show, diff, tag, branch, checkout,
  restore and reset with builder flags and INVALID refusals; the manager
  renamed the query `Git.branch()` to `currentBranch()`, since `branch()`
  is now the builder and the snapshot isn't released; `restore` of an
  unmatched pathspec fails like git. #142 is open:
  `Submodule.setUrl(String)` writes the local config, not `.gitmodules`,
  because the first consumer rewrites submodule URLs before update, plus
  #139's follow-ups. [Git facade](decisions/git-facade.md) and the facade
  row follow.
- Manager's decisions for facade PR 3 (agent B): merge, rebase, stash,
  remote, mv, cherry-pick and revert. Content conflicts return the outcome
  CONFLICTS with the paths and leave the repository mid-operation, as git
  and JGit do; local changes in the way throw CONFLICT and change nothing.
  `--continue` is `resume()`, since `continue` is a Java keyword.
  `rebase -i` is out of PR 3, planned as a typed todo list on top of
  `RebaseSquash`. Cherry-pick and revert sequences persist in git's own
  `.git/sequencer` format, so the git CLI and a new `Git` can both
  continue them. `merge` takes one revision (libgit2 has no octopus);
  `mv` is a file move plus an index update (libgit2 has no `mv`).
  [Git facade](decisions/git-facade.md) and the facade row follow.
- Manager: #135 merged as dbdb708, the gate follow-up.
  #141, facade PR 2, merged as b496b8a, with the manager's readings:
  `restore --staged` on an unborn branch fails with UNBORN_BRANCH like
  git; `checkout("HEAD")` stays on the branch; `show()` gives the commit
  header plus the first-parent patch, with no tag header and no combined
  diff; a mixed reset doesn't print git's "Unstaged changes" list. #142
  merged as 56a785d (`Submodule.setUrl`). #140 merged as f6d9ec6: Maven's
  HTTP retry count is raised to 10, about 4.6 minutes, because resolver
  2.0.23's default of 3 retries, about 30 s, was shorter than Central's
  429 window; the earlier re-run on #110 was a retry, not a fix. #139's
  first Main run, on 0ed7119, was green on Windows and macOS.
  [Git facade](decisions/git-facade.md),
  [full suite on main](decisions/full-suite-on-main.md),
  [CI and caching](concepts/ci-and-caching.md) and the master-plan rows
  follow.
- From #144's review: the Gate paragraph in
  [CI and caching](concepts/ci-and-caching.md) is re-wrapped, and the
  faster-build row drops its old gate-detection parenthetical, so the
  #135 readings say it once.
- Manager: #145 merged as c26ffa1, implementing #135's review
  should-fixes as manager's readings: a cancelled Main run is passed over
  only when none of its test rows ran a step, and the zero-steps-cancelled
  exception covers macOS rows only.
  [Full suite on main](decisions/full-suite-on-main.md),
  [CI and caching](concepts/ci-and-caching.md) and the faster-build row
  follow. #145 also required Main's `build / changes` to succeed; #146
  dropped it, because a failed `changes` job leaves the test rows
  skipped, which already counts as red.
- Manager's decisions from #110, recorded in
  [SSH through libssh2](decisions/ssh-libssh2.md) and the SSH keys row:
  the home getter is `homeSearchPath()`, returning a `List<Path>`, not
  `homeDirectory`, because on Windows libgit2's home is a search path;
  `sshKey(username, key)` uses the URL's user when the URL names one, and
  the given user otherwise, as git and ssh do.
- Owner dialog. Question: "Maven Central rate-limited (HTTP 429) the SSH
  keys PR #110's CI fill step for more than 4.6 minutes, even after #140
  raised Maven to 10 retries. It only failed because it needed two new
  test dependencies not yet in the cache. How should CI handle Central
  throttling a runner for that long?" Options: "Google mirror fallback
  (Recommended)", "Longer waits (15 s interval, about 14 min)", "Accept
  it". Answer: "Try it now". The manager's reading: a one-off re-run of
  #110's failed job, an exception to the no-retries rule; recorded in
  [conflicts.md](conflicts.md) under "Changed, but not conflicts".
- Owner: "Make sure GHA in the project heavily cache central". Owner
  dialog, three answers: "One single cache shared by all builds based on
  pom.xm hash." (the question named AGENTS.md's "Only `main` saves
  caches", so the owner replaced it knowingly); "Yes, 4 rows
  (Recommended)"; "No" to a Google mirror after a 429, which closes the
  throttling question. Agent A implements it and updates AGENTS.md. The
  new [Maven Central cache](decisions/maven-central-cache.md), a planned
  master-plan row and [CI and caching](concepts/ci-and-caching.md)
  record it.

## 2026-12-13

- Owner dialog, asked about Q1 and Q2 pulling apart (one shared cache has
  no families for four rows to fetch into), with both quoted: "One
  cross-OS cache (Recommended)": every row restores one cache keyed on the
  pom.xml hash, each row that misses fills it, the first to finish saves,
  no job waits, and per-family caches are the fallback if the cross-OS
  archive doesn't work. Q2's four rows are superseded. And "Own per-OS
  cache (Recommended)": jextract in a per-platform cache restored only by
  the libgit2 jobs. Recorded with the cross-OS constraints
  (`enableCrossOsArchive`, the Maven repository at a workspace-relative
  path since Windows' `~/.m2` is on another drive) and every
  `**/pom.xml` as the hashed files, agent A's call. Both cache conflicts
  are resolved by the owner in [conflicts.md](conflicts.md);
  [Maven Central cache](decisions/maven-central-cache.md), the master
  plan, the index and [CI and caching](concepts/ci-and-caching.md)
  follow.
- Facade PR 3, [#147](https://github.com/marvinformatics/libgit4j/pull/147)
  (open): an abort that doesn't rewind is its own outcome,
  ABORTED_WITHOUT_REWINDING (manager-approved); `-n` never moves HEAD;
  rebase refuses any local change, like git; `revert -n` keeps
  `REVERT_HEAD`, as git 2.43 does. [Git facade](decisions/git-facade.md)
  and the facade row follow.
- Brain PR #149 merged as 15abde9. Its review's should-fixes: the
  "Only `main` saves caches" bullet in
  [CI and caching](concepts/ci-and-caching.md) is re-wrapped, and
  [SSH through libssh2](decisions/ssh-libssh2.md) and
  [full suite on main](decisions/full-suite-on-main.md) cite #110 and
  #145 in their sources.
- Manager-approved decisions for facade PR 3,
  [#147](https://github.com/marvinformatics/libgit4j/pull/147) (open): an
  empty cherry-pick or revert in a sequence stops with its own outcome,
  EMPTY, keeping the state as git 2.43 does, with `skip()` as the way on
  and `resume()` stopping again; `mv` refuses any destination beyond a
  symbolic link with INVALID, a deliberate safety deviation from git
  2.43, which moves the file out of the work tree, while a symlink counts
  as a file (lstat), as in git. [Git facade](decisions/git-facade.md) and
  the facade row follow.
- More manager-approved decisions for #147: rebase drops commits whose
  patch id is already upstream, as git does, through a new public
  `Diff.patchId()` (git2-rs `patchid`); `MergeResult` carries `squash()`;
  `mv` refuses overlapping sources up front, a deliberate deviation from
  git 2.43, which fails part way; chained `-n` cherry-picks and reverts
  are allowed, as git allows them. [Git facade](decisions/git-facade.md)
  and the facade row follow.
- More manager-approved decisions for #147: `abort()` aborts either a
  cherry-pick or a revert sequence, as git 2.43 does, while `resume()`
  and `skip()` refuse the other action's sequence with git's wording;
  rebase stores its upstream in `.git/rebase-merge/libgit4j-upstream`,
  so the patch-id filter survives a stop; libgit4j refuses to take over a
  rebase the git CLI started, because libgit2 can't read git's rebase
  state. [Git facade](decisions/git-facade.md) and the facade row follow.
- Two more manager-approved deviations from git 2.43 for #147: `mv -f`
  onto a hard link of the source removes the source, where git leaves it
  on disk as untracked (rename(2) does nothing between hard links), with
  the index as in git; a negative mainline in `sequencer/opts` is refused
  with INVALID, where git accepts it.
  [Git facade](decisions/git-facade.md) and the facade row follow.
- Manager: #147 merged as 8ebca53, so facade PR 3 is done. #110 merged as
  43870db, so SSH keys are done; its Main run turned windows-x86_64 red,
  because SshIT's `@TempDir` cleanup failed while the test SSH server
  hadn't waited for its `git upload-pack` processes. Agent A's #150 fixes
  it and merges with admin bypass under the owner's "Fail, admin bypass".
  #151 (agent B, open) adds approve and reject, with the manager's
  decisions: they run only for helper-supplied credentials, approving
  when the network call succeeds and rejecting on the server's refusal,
  as the CLI does; `withConfigs` reaches the helper through
  `GIT_CONFIG_COUNT` environment entries, not `-c`, so values stay off
  the command line; `mv` `force()` sets replaced destinations aside and
  restores them on failure. [Git facade](decisions/git-facade.md), the
  facade, SSH keys, parity and faster-build rows follow.
- Manager: #147's Main run 49094560604 (8ebca53) is also red, on both
  Windows rows: the case-only rename IT fails with EXISTS/INDEX, likely
  because `core.ignorecase` makes the index find `a.txt` for `A.txt`.
  Agent B fixes it in its own PR, merged with admin bypass. `main` is
  green again only once both #150 and that fix land. The facade row
  follows.
- Owner: "I can't merge it either". The "Protect main" ruleset had an
  empty bypass list, so "Fail, admin bypass" couldn't work. Owner dialog:
  "Admin bypass, PRs only (Recommended)": the repository admin role
  (`RepositoryRole` id 5) is the ruleset's bypass actor in mode
  `pull_request`, so an admin can merge a PR past a failing check but
  nobody can push or force-push to `main`, and linear history and
  squash-only stay enforced. The question said "only for main-fix PRs",
  the manager's mistake: it left out the owner's macOS exception. Owner
  dialog, asked which should stand: "Both cases (Recommended)": the
  bypass is used for the PR that fixes a red `main` and for a PR whose
  only failures are macOS jobs that never got a runner; only the bypass
  mode is new. Done: #150 merged with it as 1b6cb2e. #152 is agent B's
  fix for the Windows case-only `mv` failure, in review.
  [Protect main](decisions/protect-main.md), the root AGENTS.md's ruleset
  description, and the SSH keys, facade and faster-build rows follow.
- Owner dialog on what 0.3.0 needs, among `rebase -i` in the Git facade,
  the unbounded sideband buffer in `RemoteCallbacks` and libgit2
  removing its working directory: "Both security fixes, not -i
  (Recommended)". Both security follow-ups land before 0.3.0, beside the
  musl builds and the generator PR; the facade's `rebase -i` waits for a
  later release. Squash and fixup on the core API (#105) stay in.
  [One big release](decisions/one-big-release.md),
  [Git facade](decisions/git-facade.md) and the security, facade, 0.3.0
  and "Still needed for 0.3.0" parts of the master plan follow.
- Manager: #152 merged with admin bypass as fc97c12; its Main run is
  being watched. Manager's decision: the site's aggregated Javadoc tracks
  `main`, and each release's Javadoc stays on Central.
  [Docs site](decisions/docs-site.md) and the Javadoc row follow.
- Owner: "For now, let's no implement interactive support". Owner
  dialog, asked what happens to #105's merged squash and fixup: "Keep
  #105, nothing more (Recommended)". #105 stays and ships in 0.3.0; no
  further interactive work (no facade `rebase -i`, no todo editing, no
  reword or edit) until the owner says so. This narrows the earlier
  "interactive rebase is in 0.3.0" decision rather than reversing it.
  [One big release](decisions/one-big-release.md),
  [Git facade](decisions/git-facade.md), [conflicts.md](conflicts.md)
  under changed orders, and the master plan's interactive rebase,
  facade, agent B, 0.3.0 and "Still needed for 0.3.0" parts follow.
- Security follow-ups: libgit2 removing its working directory is worked
  around in [#153](https://github.com/marvinformatics/libgit4j/pull/153),
  open, which also caps the sideband line at 65516 characters (manager's
  decisions, both in one PR).
  Owner dialog, asked whether agent B's draft report should go to
  libgit2's private security channel: "You send it privately
  (Recommended)": the owner reads the draft and sends it under their own
  name; agents send nothing; the report is pending. The brain keeps the
  libgit2 mechanism out until the report is public.
  [Upstream fixes](decisions/upstream-libgit2-fixes.md) and the two
  security rows follow.
- Manager: `main` is green again. Main run 49097899560 on fc97c12 (#152)
  passed every row, Windows included. #151 merged as b28f610, so
  credential approve and reject are done. The facade row follows.
- Brain PR #154 merged as 51c4456. Its review's should-fixes:
  [Git facade](decisions/git-facade.md) adds #151's never-null
  `Diff.patchId()`; the working-directory security row drops its
  repeated title; the facade row's status cell keeps only status and
  links, since its decisions live in the Git facade page.
- Manager: #148 merged as dc454c0. One cross-OS Maven repository cache,
  keyed on every `pom.xml`, the `.mvn` config (`maven.config`,
  `settings.xml`, the wrapper properties) and the `setup-build` action,
  restored by every job and saved by the first api job to finish
  filling it, on pull requests and `main` pushes only; libgit2 jobs,
  `libgit2-snapshot` and a job holding an unpublished libgit4j-libgit2
  never save it; a per-OS jextract cache, restored by the libgit2 jobs
  and, while libgit4j-libgit2 is unpublished, by the api rows; one
  `prune-caches` job, deleting superseded Maven repository keys on
  `main`, the only job in `main.yml` with `actions: write`.
  [CI and caching](concepts/ci-and-caching.md),
  [Maven Central cache](decisions/maven-central-cache.md) and the
  caching rows follow.
- Manager: #155 merged as 4f457c2. Unreadable or encrypted default SSH
  keys are skipped and named, an RSA key under a default name is
  skipped, and on a URL-user mismatch the keys are tried as the URL's
  user with the password never sent.
  [SSH through libssh2](decisions/ssh-libssh2.md) and the SSH keys row
  follow.
- Manager: #153 merged as 7af2e5f, so both 0.3.0 security follow-ups are
  done: a remote's sideband line is split at 65516 characters (the
  pkt-line payload limit), and libgit2 removing its working directory is
  worked around. The two security rows follow.
- Brain PR #157 merged as ba86d2c.
- Manager's decision, deviating from the owner's Q5 answer ("Own per-OS
  cache (Recommended)", jextract restored only by the libgit2 jobs):
  while libgit4j-libgit2 is unpublished, the api rows restore jextract
  too, because in that phase they build libgit2 themselves and need it.
  The owner was told on 2026-12-13.
  [Maven Central cache](decisions/maven-central-cache.md) follows.
- Manager: #158 merged as 4144f6d. The default SSH key check allow-lists
  what libssh2 reads: PKCS#8 and SEC1 EC keys on P-256, P-384 and P-521
  are usable; PKCS#8 Ed25519, Ed448, X25519, other curves and malformed
  keys are skipped and named. libssh2 signs Ed25519 key files only in
  OpenSSH format. It also carries #148's should-fixes: the prune
  script's here-string, `save: false` in `publish.yml`, and the
  duplicate permissions block dropped.
  [SSH through libssh2](decisions/ssh-libssh2.md),
  [CI and caching](concepts/ci-and-caching.md) and the SSH keys row
  follow.
- Manager's decision on the 0.3.0 release order: #156 (the 0.3.0 docs,
  README and site Javadoc, with the review follow-ups for `mv`,
  credential helpers and remote lines) passed review and merges right
  before `v0.3.0` is cut, after the snapshot-end PR, so `main` never
  advertises an unpublished 0.3.0 on Central. Agent B drafted the
  snapshot-end PR locally; it waits for musl (#111) and the generator
  PR, then for the owner's go. The master plan's 0.3.0 row and "Still
  needed for 0.3.0" follow.
- Owner dialog: the first Main run with #148's shared cache found no
  saved cache, five OS rows each downloaded all 724 Maven files from
  Central at once, and Central rate-limited the Linux row (HTTP 429),
  turning `main` red. The cache is saved now (115 MB). Answer: "Re-run
  that job once (Recommended)", a one-off re-run of the failed
  linux-x86_64 job, an exception to the no-retries rule for this first
  cache switch only. It went unused: the next Main run, on ba86d2c,
  passed first. [conflicts.md](conflicts.md) under changed orders
  follows.
- Owner dialog: git 2.43 can't reliably stash in a SHA-256 repository.
  Answer: "You report it privately (Recommended)": the owner sends a
  report to git's private security list under their own name, an agent
  drafts it into a local file outside every repository, agents send
  nothing, and the public docs stay vague until it's fixed. The report
  is pending. #159 (in review) compares the stash test with the CLI on
  SHA-1 only. [Upstream fixes](decisions/upstream-libgit2-fixes.md) and
  the stash row follow.
- Manager: #156 passed its re-review; its should-fixes add the eight
  platforms to the README and `save: false` to the docs job. "Still
  needed for 0.3.0" follows.
- Owner: "Please get me a new agent reviewing and merging dependabot
  PRs". The manager's reading: a standing Dependabot agent reviews
  Dependabot PRs and merges each on `APPROVE` plus green CI, as the
  root AGENTS.md's merge rules say; bumps of the `libgit2/` images are
  out of its scope and go into the combined images PR. The master
  plan's agent list follows.
- Owner: "Seems there are several PRs open for -7-SNAPSHOT, should be
  just one". The manager's reading: one batch of `libgit2/` updates
  produces exactly one PR; Dependabot groups the libgit2 image bumps,
  and `libgit2-build-bump.yml` never opens a second release PR or
  claims a build number already in use. The eight duplicates (#160 to
  #162, #164, #167 to #170) are closed in favour of one combined images
  PR at `8-SNAPSHOT`, #175.
  [libgit2 versioning](decisions/libgit2-versioning.md) and the agent
  list follow.
- Owner: "Why build 8 and 9? Do we have that many releases? Since
  when?" Owner dialog: Central has rc.1-1 to rc.1-3, and builds 4 to 8
  were snapshots only, one per change to the `libgit2/` packaging.
  Asked which version the snapshot-end PR releases to Central: "Renumber
  to rc.1-4". The snapshot phase ends by releasing libgit4j-libgit2
  `2.0.0-rc.1-4`, not rc.1-8: a one-time exception to "every `libgit2/`
  change increments `<libgit2.build>`", which the option named. The
  snapshots `4-SNAPSHOT` to `8-SNAPSHOT` on GitHub Packages were never
  released, and rc.1-4 sorts below them.
  [Snapshot phase](decisions/snapshot-phase.md),
  [libgit2 versioning](decisions/libgit2-versioning.md),
  [conflicts.md](conflicts.md) under changed orders and the master
  plan's 0.3.0 parts follow.
- Owner dialog on the Windows SSH test cleanup: the test SSH server's
  repository folder stays locked for 1 to 12 ms after every git process
  has exited, with no process holding it and Defender ruled out, so the
  cleanup fails at random. Asked whether a bounded wait in
  `SshGitServer.close()` fits "no retries, fix the mechanism":
  "Investigate further first". No bounded wait yet; the holder is named
  first with a pinned Sysinternals handle tool on the Windows runners,
  and `main` stays red at random meanwhile. A new master-plan row
  follows.
- Manager: merged since the last batch update: #174 as 8e072a3 (only the
  deploy plugin is filled in the jobs that deploy a libgit4j-libgit2
  the api depends on), #165 as 6250b10 (failsafe 3.7.0), #163 as 940303b
  (bcpkix 1.87) and #175 as 84d74b9 (the combined images PR, at
  `8-SNAPSHOT`). [libgit2 versioning](decisions/libgit2-versioning.md)
  and the Dependabot agent entry follow.
- Owner dialog, after Central rate-limited CI three times (#166, #176
  and `main`) when a pom change missed the shared cache and about 17
  jobs downloaded from Central at once: "One fill job, only on a miss
  (Recommended)". A quick check first sees whether the cache key
  exists; on a hit nothing changes and no job waits; on a miss, one
  Linux job downloads and saves, and the other rows wait for it, then
  build offline. This replaces Q4's "on a miss each row fills itself,
  and the first to finish saves; no job waits for another" for the miss
  case only. Agent C implements it. Also merged: #166 as 46f5068
  (surefire 3.7.0).
  [Maven Central cache](decisions/maven-central-cache.md),
  [conflicts.md](conflicts.md) under changed orders,
  [CI and caching](concepts/ci-and-caching.md) and the heavy-caching
  row follow.
- Owner: "Make sure to cache mvnw download too". The manager's reading:
  in the one-fill-job design, the Maven wrapper's distribution download
  is cached and filled the same way as the Maven repository, so no row
  downloads it on a hit.
  [Maven Central cache](decisions/maven-central-cache.md) and the
  heavy-caching row follow.
- Owner dialog, asked with the 2026-12-12 "together" resolution quoted
  when the snapshot-end PR #178 (approved, every row green) should
  merge, since it publishes libgit4j-libgit2 `2.0.0-rc.1-4` to Central
  while 0.3.0 still waits: "If no tasks left, merge 178". #178 merges
  only once no other 0.3.0 task is left (the manager's list: the
  Windows SSH cleanup, the one-fill-job caching, #177, #172 and #176),
  then #156, then the owner's `v0.3.0`, back to back, which keeps the
  2026-12-12 resolution. [Snapshot phase](decisions/snapshot-phase.md),
  [one big release](decisions/one-big-release.md),
  [conflicts.md](conflicts.md) and the master plan's snapshot,
  release-order and 0.3.0 parts follow.
- Owner: "156 before 178". The release order becomes the remaining
  0.3.0 tasks, then #156 (docs), then #178 (snapshot end, rc.1-4), then
  the owner's `v0.3.0`. [Snapshot phase](decisions/snapshot-phase.md),
  [one big release](decisions/one-big-release.md),
  [conflicts.md](conflicts.md) and the master plan follow.
- Manager: #159 merged as 73e2475; the stash test compares with the CLI
  on SHA-1 only. The stash row follows.
- Brain PR #179 merged as 16b96d4. Its review's should-fix:
  [Maven Central cache](decisions/maven-central-cache.md) credits the
  fill job to Q6 and "pull requests and `main` alike" to Q1.
- Owner: "Why number of snapshots not going down?" Owner dialog, asked
  whether to delete the snapshots nothing will use after 0.3.0: "Delete
  after v0.3.0 (Recommended)". After `v0.3.0` is published and `main`
  no longer depends on any snapshot, an agent deletes six snapshot
  versions from GitHub Packages: libgit4j-libgit2
  `2.0.0-rc.1-4-SNAPSHOT`, `2.0.0-rc.1-5-SNAPSHOT`,
  `2.0.0-rc.1-7-SNAPSHOT` and `2.0.0-rc.1-8-SNAPSHOT`, and libgit4j-api
  and libgit4j-lfs `0.3.0-SNAPSHOT`. Releases stay, including the
  `2.0.0-rc.1-4` release; deleting is permanent.
  [Snapshot phase](decisions/snapshot-phase.md) and the master plan's
  release order follow.
- Manager: agent C's #180 (in review) implements one fill job on a
  miss. The version job looks up the key; on a miss one Linux job
  fills and saves the Maven cache while every other Maven job waits,
  then restores the exact key and never downloads; on a hit the fill
  is skipped and nothing waits. The Maven wrapper distribution is
  cached in the same entry under one cross-OS key. On #180 and the
  closed proof draft #181, only the fill job downloaded on a miss, and
  no job downloaded on a hit. The heavy-caching row follows.
- Manager: #172 merged as 74c4494 (a bump workflow for Alpine's apk
  packages) and #176 as 1f7ca72 (Dependabot grouping, and one libgit2
  release PR at a time).
  [libgit2 versioning](decisions/libgit2-versioning.md) and the master
  plan's release order follow.
- Manager: #177 merged as 931d334. A credential helper call is killed
  only when it is abandoned, as the git CLI does, with tests; on
  Windows, a process that Git for Windows' shell starts in the
  background escapes an abandoned call.
  [Git facade](decisions/git-facade.md) and the facade row follow.
- Owner dialogs on the Windows SSH test cleanup. File tracing proved
  the cause: the test server's own git process exits normally (code
  0), Java is told, and the Windows kernel closes that dead process's
  handle on `repo.git` 47 to 77 ms later, with no other holder and no
  signal to Java. Answer: "Screw windows. Raise an issue, but leave as
  is". Then, asked what happens when that failure is the only red row:
  "Can we just thread sleep 1 s?" A GitHub issue records the lock and
  its cause; `SshGitServer.close()` sleeps a fixed 1 s on Windows after
  its git processes exit (only on Windows, the manager's reading), the
  owner's own exception to "no timeout bumps, fix the mechanism", in
  test code only. Agent A does it in #173. [conflicts.md](conflicts.md)
  under changed orders and the Windows row follow.
- Manager: the Windows lock issue is #182. #173 sleeps 1 s only on
  Windows and only when the server started a git process. The Windows
  row and [conflicts.md](conflicts.md) link both. This supersedes the
  earlier "Investigate further first" entry and its "No bounded wait
  yet": the investigation is done, and the 1 s sleep is the bounded
  wait.
- Manager: #180 merged as 7ecaee5. On a hit nothing waits; on a miss
  one Linux fill job downloads and saves; the wrapper's distribution
  shares the same cross-OS cache entry; prune keeps a superseded key
  for a day; a manual Release run fills for itself and saves nothing.
  [CI and caching](concepts/ci-and-caching.md),
  [Maven Central cache](decisions/maven-central-cache.md) and the
  heavy-caching row (done) follow.
- Manager: #156 dropped its `save: 'false'` on the docs job when it
  merged main (head ae65a7a), since #180 removed that input. The
  release order follows.
- #183's review: the snapshots to delete are spelled out in full
  (`2.0.0-rc.1-4-SNAPSHOT` and so on), and the `2.0.0-rc.1-4` release
  stays. The Windows row states the traced cause only, and the 1 s
  sleep moves to [conflicts.md](conflicts.md)'s Resolved section.
- Manager: #173 (head ef36e01) names the 1 s Windows-only grace in the
  SSH test server's `close()` (#182) as the no-timeout-bumps rule's
  second exception in AGENTS.md. [conflicts.md](conflicts.md) follows.
- Brain PR #183 merged as c048cf3. Its review's should-fix: one blank
  line, not two, before the first entry under changed orders in
  [conflicts.md](conflicts.md).
- Manager: #173 merged as cf10bdf: the Windows-only 1 s grace in
  `SshGitServer.close()`, the AGENTS.md second exception and #177's two
  should-fixes. The Windows row is done; #182 stays open for the real
  fix. No 0.3.0 task is left before #156 and #178; the release order
  follows.
- Manager: #156 merged as d5dcab6; its docs job restores the Maven
  cache as an api job on a push and fills it otherwise, checks out
  submodules only for its own fill, and takes the assembled
  libgit4j-libgit2 from the run's artifact. #178's review found that
  #180's cache key ignores whether libgit4j-libgit2 was assembled, so
  after #178's merge run the `v0.3.0` release and later offline builds
  would miss `2.0.0-rc.1-4`. Agent C fixes it in its own PR, merged
  before #178; agent B fixes #178's past tense in `docs/building.md`,
  then merges main once C's fix is in. Release order: C's cache-key
  fix, then #178, then `v0.3.0`. The master plan,
  [one big release](decisions/one-big-release.md) and
  [snapshot phase](decisions/snapshot-phase.md) follow.
- Manager: C's cache-key fix is #184, merged as acdbd8c.
  `maven-repository-key.sh` appends `-assembled` when the run
  assembles the libgit4j-libgit2 the api depends on; every Maven job
  in a run that can assemble passes the flag, and prune treats the
  suffix like any key. Proven on throwaway draft #185, now closed.
  [CI and caching](concepts/ci-and-caching.md),
  [Maven Central cache](decisions/maven-central-cache.md) and the
  release order follow; #178 is next.
- Manager: #178 merged as dbffaf7. The snapshot phase is over, and
  `2.0.0-rc.1-4` is releasing from `main`. Next, the owner publishes
  `v0.3.0`, then the six snapshot versions are deleted from GitHub
  Packages. [Snapshot phase](decisions/snapshot-phase.md) and the
  master plan follow.
- Owner: "Start telling support agents to finish their tasks and
  stop". The coding and support agents wrap up; the brain agent keeps
  running (manager's reading). Once the owner publishes `v0.3.0`, the
  held batch is rebased, records `v0.3.0` and goes to a PR.
- Manager: run 49173864970's attempt 2, a re-run after a Central 429
  on attempt 1, released libgit4j-libgit2 `2.0.0-rc.1-4` to Central,
  GitHub Packages and the `libgit2-v2.0.0-rc.1-4` GitHub release, with
  `compare-registries` green. Owner dialog on the docs site deploy,
  which failed because the re-run left two `github-pages` artifacts in
  one run (a bug in #156's wiring): "Fix PR + manual run
  (Recommended)". The manager ran `docs.yml` on `main` by hand; agent
  B opens a PR naming the Pages artifact per run attempt.
  [Docs site](decisions/docs-site.md), [snapshot
  phase](decisions/snapshot-phase.md) and the master plan follow.
  Next: the owner publishes `v0.3.0`.
- Manager: #186 merged as 09b4f37. The docs build names its Pages
  artifact `github-pages-<attempt>` and passes the name to the deploy
  job, so a full or deploy-only re-run deploys exactly one artifact.
  The manual `docs.yml` run deployed the site with the rc.1-4 Javadoc.
  [Docs site](decisions/docs-site.md) and the docs-site row (done)
  follow. Next: the owner publishes `v0.3.0`.
- Owner: "Publish 0.3.0". Agent B creates the `v0.3.0` GitHub release
  on `main` (manager's reading). Once it is on Central, the held batch
  is rebased, records `v0.3.0` and goes to a PR.
- Manager: `v0.3.0` was tagged on 09b4f37. libgit4j-lfs 0.3.0 is on
  Central and GitHub Packages; libgit4j-api 0.3.0 is on neither. The
  release run 49184975051 and a Release run by hand, 49187935889, both
  stopped at the probe that asks Central whether the version exists,
  after about 4 minutes of HTTP 429.
- Owner dialog, asked what next for the unpublished api: "Give me the
  URL for pom on central?", a question back, no decision yet.
- Owner dialog: "After a v* release nothing moves main to the next
  version; after 0.2.0 that was a hand-made PR. Which version should
  main move to after 0.3.0?" Answer: "0.4.0-SNAPSHOT (Recommended)".
  A PR moves `main` once the api is out.
  [Releasing](concepts/release-and-publish.md) and the master plan
  follow.
- Owner dialog, after the owner's Central Portal screenshot showed
  deployments for libgit4j-lfs 0.3.0 and libgit4j-libgit2 rc.1-4, none
  for libgit4j-api 0.3.0, and the banner "Monthly publishing limits
  are now in effect": "How do we get api 0.3.0 out?" Answer: "Fix the
  check, then re-run (Recommended)". Agent C's PR makes the "is it on
  Central?" probes ask the authenticated Central Portal API instead of
  the public directory, a truly unknown answer still failing safe, and
  checks the monthly limits; after it merges, the manager runs Release
  by hand for `v0.3.0`. [Releasing](concepts/release-and-publish.md)
  and the master plan follow.
- Manager: `v0.3.0` is fully published. #188 merged as 76179d4: the
  Central probes ask the Publisher API (`central-state.sh`), and a
  by-hand Release run takes its scripts from `main`. The by-hand
  Release run 49196800610 published libgit4j-api 0.3.0 to Central and
  GitHub Packages with no 429s and `compare-registries` green; the api
  jars are attached to the release, and Central served both the api
  and lfs 0.3.0 poms. Agent C's #189 (#188's remaining should-fixes)
  and #190 (`main` to `0.4.0-SNAPSHOT`) are in review. Next: the
  snapshot deletion and #190.
  [Releasing](concepts/release-and-publish.md),
  [snapshot phase](decisions/snapshot-phase.md) and the master plan
  follow.
- Manager: the snapshot deletion is done. Agent C deleted exactly
  libgit4j-libgit2 `2.0.0-rc.1-4-SNAPSHOT`, `-5-SNAPSHOT`,
  `-7-SNAPSHOT` and `-8-SNAPSHOT`, and libgit4j-api and libgit4j-lfs
  `0.3.0-SNAPSHOT`, from GitHub Packages; libgit4j-libgit2 rc.1-1 to
  rc.1-4, libgit4j-api 0.1.0, 0.2.0 and 0.3.0 and libgit4j-lfs 0.3.0
  remain. [Snapshot phase](decisions/snapshot-phase.md) and the master
  plan follow.
- Manager: agent C checked Central's monthly publishing limits:
  enforced per calendar month since 2026-10-01; a 90th-percentile
  guide of about 7 releases, 78 MB and 1,167 files a month; December
  so far about 8 releases and 135 MB, mostly the libgit2 jars; going
  over starts a 30-day grace period; the real limits are only in the
  owner's Usage Center, which the owner is told to check, requesting
  an exemption if needed. An open item for the owner, not a decision:
  the master plan's open questions and
  [releasing](concepts/release-and-publish.md) follow.

## 2026-12-14

- Owner dialog: `main` went red on Windows x86 in #188's merge run:
  `SshIT.failsWithAuthWhenTheServerAcceptsNoneOfTheKeys` could not
  delete its temp folder `stranger` ("being used by another process"),
  the #182 late-handle problem on a folder the 1 s grace does not
  cover (likely the client-side ssh process's key folder), blocking
  #189, #190 and #191 through the red-main gate. Answer: "Admin-bypass
  the three PRs". #189 merged as 01a69bd and #190 (`main` to
  `0.4.0-SNAPSHOT`) as 3816419, both with admin bypass; #191 follows
  once its review approves. Windows stays as is; the case belongs
  under #182. [conflicts.md](conflicts.md) under resolved orders and
  the Windows row follow.
- Manager: the first consumer is on libgit4j 0.3.0 from Maven Central,
  with no gaps left. #189's review left one should-fix for a later PR:
  `publish-to-central.sh` sets one trap that also removes the `bundle`
  temp directory. [Releasing](concepts/release-and-publish.md) and the
  master plan follow.
- #191's review: the 0.3.0 milestone cell is in the past tense,
  [releasing](concepts/release-and-publish.md)'s state heading is
  2026-12-14, and [the brain's AGENTS.md](AGENTS.md) says its dates
  are UTC−3 local dates.
- Brain PR #191 merged as 615dc3c, with green CI and no bypass. Its
  review's should-fix: [the brain's AGENTS.md](AGENTS.md) says a typed
  owner message's date and time stay in UTC.

## 2026-12-16

- Owner, on libgit2#7568 failing upstream CI: fix it, and "make sure to
  have build passing locally (to the best of you ability) before you
  push". Recorded in
  [upstream fixes](decisions/upstream-libgit2-fixes.md): every push to a
  libgit2 PR is preceded by a local libgit2 build and test run on what can
  be reproduced, and the report names the CI rows that could not be.
- Carried #191's should-fix commit, never pushed, onto this branch.
- libgit2#7568 rebased on libgit2's main and force-pushed as be47088fd
  (manager's report). A maintainer committed the push format-mismatch
  check (52c0c1018) and the commit-graph checksum sizing (599cf1d61) to
  main, so the PR dropped both. It now carries `object-format` on push,
  the commit-graph hash version with a `parent_indices` leak fix (the CI
  failure), the pack index stride and the multi-pack-index hash version.
  Windows failures were a runner unzip issue fixed on main. Verified
  locally in libgit2's CI image except online and proxy tests; the new run
  waits on maintainer approval. Updated
  [upstream fixes](decisions/upstream-libgit2-fixes.md) and the master plan.

## 2026-12-21

- The bot's [#196](https://github.com/marvinformatics/libgit4j/pull/196) bumped libgit2 from v2.0.0-rc.1 to v2.0.0,
  as libgit4j-libgit2 `2.0.0-1`. It was red because the binding lists were
  stale. Owner, asked whether to push the fix to the bot's branch: "Commit
  and push (Recommended)". The commit added 45 symbols to `includes.txt`
  and updated `not-bound.txt`; recorded in
  [bind and wrap everything](decisions/bind-and-wrap-everything.md).
- Owner, told of two bugs in libgit2 2.0.0's `deprecated.h` and asked
  whether to prepare an upstream fix: "Raise PRs". Raised as one PR with
  two commits, libgit2#7619, pending (manager's reading of the grouping
  rule). Recorded in
  [upstream fixes](decisions/upstream-libgit2-fixes.md).
- Owner: "Enable auto merge+squash on 196". Told that auto-merge could
  merge before the fresh-agent review, against AGENTS.md's merge rule:
  "I already approved the pr". Recorded as resolved in
  [conflicts.md](conflicts.md): an exception for #196 only.
- Owner: "196 merged" (f6fde46). Main run 50841150371 released
  libgit4j-libgit2 `2.0.0-1` to Central and GitHub Packages, signed once,
  comparison green, with the `libgit2-v2.0.0-1` release. The master plan's
  "move to 2.0.0 final" is done;
  [libgit2 versioning](decisions/libgit2-versioning.md),
  [the libgit2 module](concepts/libgit2-module.md) and
  [releasing](concepts/release-and-publish.md) follow.
- libgit2#7568 merged upstream on 2026-12-19 and is in v2.0.0;
  libgit2#7569 is not. The bot opened #198, moving the api to `2.0.0-1`.
  The master plan lists the api work #196's review found (the review
  returned `APPROVE` after the merge), and lifting the SHA-256 push and
  commit-graph refusals.
- Owner: "Merge dependabot PRs". #197 and #195 merged on a fresh-agent
  `APPROVE` and green CI; #194 was approved, held for #196's publish run,
  and merged by the owner.
- Owner, with a screenshot of the warm-up's `WagonExcluder`
  `ClassNotFoundException` from `go-offline-maven-plugin`: "After 196 is
  published, please fix warning on photo". #199 is in review; recorded in
  the master plan.
- #200's review, two should-fixes: [releasing](concepts/release-and-publish.md)
  says its Central usage figure stops at 2026-12-14, and the master plan
  names the maintainer's commit-graph checksum fix (599cf1d61).
- Owner, told that #198 does not compile (the checkout progress callback
  must return `int`) and asked whether to take it on: "Fix it, plus
  SHA-256". #198 gets the callback fix, the `not-wrapped.txt` and docs
  updates, and the lifting of the SHA-256 push and commit-graph refusals
  with an HTTP or SSH push test; wrapping the new status API stays a
  separate PR. Recorded in the master plan.
- #199 merged as 3990ac7 on a fresh-agent `APPROVE` and green CI: the fill
  runs `dependency:go-offline` and logs no `WagonExcluder` warning. The
  master plan and [CI and caching](concepts/ci-and-caching.md) follow.
- `git_odb_foreach` needs no refusal for packed SHA-256 repositories on
  libgit2 2.0.0, which has the pack index stride fix; the master plan and
  [upstream fixes](decisions/upstream-libgit2-fixes.md) say so.
- The #198 work runs in a coding agent (manager's report): the callback
  fix, 2.0.0's struct and payload changes, `not-wrapped.txt`, lifting the
  SHA-256 push and commit-graph refusals with HTTP and SSH push tests,
  and docs.
- Brain PR #200 merged as cc01701, the last brain PR.
- Owner: "Brain work can go straight to main without PR or build". It
  conflicts with AGENTS.md and the ruleset, and with the owner's "Keep it
  as it is" of 2026-12-11. Asked again: "Direct push, bypass rule
  (Recommended)". Asked whether a server-side guard should back the
  local hook: "Only allow me to bypass it". Recorded in
  [conflicts.md](conflicts.md) as a reversal,
  [the OKF brain](decisions/okf-brain.md),
  [protect main](decisions/protect-main.md) and the master plan. These
  records travel in #201, which adds `.githooks/pre-push`, makes
  `main.yml` ignore brain-only pushes and changes both AGENTS.md files;
  the ruleset's bypass becomes the organization admin role in `always`
  mode once it merges.
- #201 merged as 51d10bc, and the ruleset's only bypass is now the
  organization admin role in `always` mode.
  [Protect main](decisions/protect-main.md) and the master plan say so.
  The brain agent sets the hook per push, with `-c core.hooksPath=`, not
  with `git config`; [the OKF brain](decisions/okf-brain.md) says why.
  This entry is the first brain change pushed straight to `main`.
- #198's fresh review is `APPROVE`; its should-fixes are being applied
  (manager's report). Recorded in the master plan.
- Owner: "198 is approved". Asked when to merge, with the should-fixes
  still being applied: "After the fixes (Recommended)": the owner's
  approval carries over, for #198 only. Recorded in
  [conflicts.md](conflicts.md) under changed, not conflicts.
- #198 merged as 4fcec2f: the api is on libgit4j-libgit2 `2.0.0-1`.
  SHA-256 push over HTTP and SSH and SHA-256 commit-graph writing are no
  longer refused; the remote rename refusals stay. The master plan,
  [upstream fixes](decisions/upstream-libgit2-fixes.md),
  [bind and wrap everything](decisions/bind-and-wrap-everything.md),
  [libgit2 versioning](decisions/libgit2-versioning.md) and
  [releasing](concepts/release-and-publish.md) follow. #198 also moved the
  root AGENTS.md to the per-push hook form;
  [the OKF brain](decisions/okf-brain.md) says so.
- Owner, on issue #192 (a libgit2 network call pins the virtual-thread
  carrier): "Is this fixable now?" (the manager: yes, in the api alone).
  Asked whether to start the fix: "Document it only". #202 documents it
  and is in review; #192 stays open. Recorded in the master plan and
  [network operations](concepts/network-operations.md).
- Owner: "Merge 202 when ready, then release". #202 merged as 97f3ed2
  after four reviews and green CI; Main run 50861031976 was green on
  every platform for #198. `v0.4.0` was released on 97f3ed2: Release run
  50865680278 published libgit4j-api and libgit4j-lfs to Central and
  GitHub Packages on its second attempt, after a macOS job that never got
  a runner; the lfs comparison hit a Central 429 and passed in the
  manager's by-hand run 50872901827. The master plan,
  [releasing](concepts/release-and-publish.md) and
  [network operations](concepts/network-operations.md) follow. `main`
  stays on `0.4.0-SNAPSHOT` until the owner names the next version.
- Owner, asked to make libgit4j's GitHub repository SHA-256 and told it
  can't be converted: "Leave as is for now. Prefer sha256 in future new
  repos". New page:
  [the repository stays SHA-1](decisions/github-repository-stays-sha1.md).
  The part about future repositories is outside this brain.
- Owner, asked which version `main` moves to after 0.4.0:
  "0.5.0-SNAPSHOT (Recommended)". #203 merged as 20866b8, and #204
  (a735c1d) pointed the README's dependency at 0.4.0. The master plan
  and [releasing](concepts/release-and-publish.md) follow.
