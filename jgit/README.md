# libgit4j-jgit

A drop-in replacement for a subset of [Eclipse JGit](https://www.eclipse.org/jgit/) porcelain, implemented on the libgit4j API (libgit2 2.x).
Classes live in the same `org.eclipse.jgit.*` packages and keep JGit's public signatures, so callers swap the dependency and keep their code:

```xml
<dependency>
  <groupId>com.marvinformatics.libgit4j</groupId>
  <artifactId>libgit4j-jgit</artifactId>
  <version>${libgit4j.version}</version>
</dependency>
```

Remove `org.eclipse.jgit:org.eclipse.jgit` at the same time: both jars define the same classes.
What libgit4j-jgit adds over JGit is SHA-256 repositories (clone, shallow fetch by id, checkout, submodules).

## Scope

The v1 subset is the porcelain a typical clone-and-checkout caller uses: init, add remote, shallow fetch of one commit, full clone with checkout of an abbreviated id or branch, submodule init/update/status with a config rewrite in between, token credentials, and the test-fixture helpers such callers use (add, commit, push, submodule add).
Anything outside that subset is not present; a missing method is a compile error, not a runtime surprise.

The signatures follow JGit 8.0.0.202612020050-r.
JGit is licensed under the Eclipse Distribution License 1.0; see [NOTICE](NOTICE).

## Compatibility table

Status: **supported** (same observable behaviour, checked against real JGit by the compat tests), **partial** (works, with the listed difference), **not supported** (absent).

### `org.eclipse.jgit.api`

| Type / member | Status | Notes |
|---|---|---|
| `Git.init()`, `Git.open(File)`, `Git.open(File, FS)`, `Git.wrap`, `new Git(Repository)`, `close()`, `getRepository()` | supported | `FS` argument is accepted and ignored. |
| `Git.cloneRepository()` | supported | |
| `Git.remoteAdd/fetch/checkout/add/commit/push` | supported | |
| `Git.submoduleAdd/submoduleInit/submoduleUpdate/submoduleStatus` | supported | |
| Every other `Git` command (`log`, `status`, `merge`, `pull`, `reset`, `tag`, `branch*`, `stash*`, `lsRemote`, `gc`, ...) | not supported | |
| `InitCommand.setDirectory/setBare/setInitialBranch/setFs/call` | supported | `setGitDir`, `setRelativeDirs` not supported. JGit 8.0.0 has no object-format setter on `InitCommand` or `CloneCommand`, so there is none here: repositories start as SHA-1 and switch on fetch (see `FetchCommand`). |
| `CloneCommand.setURI/setDirectory/setBare/setBranch/setCloneSubmodules/setTagOption/setNoTags/call` | supported | `setDepth`, `setMirror`, `setNoCheckout`, `setBranchesToClone`, `setCloneAllBranches`, `setRemote`, `setProgressMonitor`, `setCallback` not supported. |
| `RemoteAddCommand.setName/setUri/call` | supported | Returns a `RemoteConfig` with name, URIs and the default fetch refspec. |
| `FetchCommand.setRemote/setRefSpecs(String...\|RefSpec...\|List)/setDepth/setTagOpt/getRemote/getRefSpecs/getTimeout/call` | partial | Returns a `FetchResult` without tracking-ref updates or messages. Fetching a 64-hex commit into an empty SHA-1 repository switches it to SHA-256 first, like `git clone` does. |
| `CheckoutCommand.setName/call` | partial | Branch names, tags, remote-tracking names and (abbreviated) ids. Returns the local branch `Ref`, or `null` when HEAD is detached, as JGit does. `setCreateBranch`, `setStartPoint`, `setForced`, `addPath`, `setOrphan` not supported. A dirty-tree conflict throws `JGitInternalException` instead of `CheckoutConflictException`. |
| `SubmoduleInitCommand.call` | supported | `addPath` not supported. |
| `SubmoduleUpdateCommand.call` + `setCredentialsProvider/setTimeout` | supported | `addPath`, `setFetch`, `setStrategy`, `setCallback` not supported. |
| `SubmoduleStatusCommand.call` | supported | Same rules as JGit: MISSING, UNINITIALIZED, REV_CHECKED_OUT, INITIALIZED; keyed by path. `addPath` not supported. |
| `SubmoduleAddCommand.setPath/setURI/setName/call` | partial | `setName` must equal the path (libgit2 names submodules by path). |
| `AddCommand.addFilepattern/addFilepatterns/call` | partial | Returns a `DirCache` that only exposes `getEntryCount()`. `setUpdate`, `setAll`, `setWorkingTreeIterator` not supported. |
| `CommitCommand.setMessage/setAuthor/setCommitter/setSign/setNoVerify/getMessage/getAuthor/getCommitter/call` | partial | Hooks never run (`setNoVerify` is a no-op). `setSign(true)` throws `UnsupportedOperationException`. Default identity: `user.name`/`user.email`, else the OS user at the host name, like JGit. |
| `PushCommand.setRemote/setRefSpecs/getRemote/getRefSpecs/call` | partial | Remote may be a name or a URL. Explicit refspecs are required. Returns one `PushResult` without per-ref status; rejected refs are not reported. |
| `TransportCommand.setCredentialsProvider/setTimeout` | partial | `setTimeout` is process-wide, not per command: it sets libgit2's global server timeout before the transfer, so concurrent commands share it and the last value set wins. `setTransportConfigCallback` not supported. |
| `GitCommand.getRepository/call` | supported | |

### `org.eclipse.jgit.api.errors`

| Type | Status | Notes |
|---|---|---|
| `GitAPIException`, `RefNotFoundException`, `InvalidRemoteException`, `InvalidRefNameException`, `NoFilepatternException`, `NoMessageException`, `JGitInternalException` | supported | |
| `TransportException` | supported | Thrown for libgit2 network failures (network/HTTP/TLS errors, auth, certificate, EOF, timeout), so retry policies keyed on it keep working. Messages differ from JGit's. |

### `org.eclipse.jgit.lib`

| Type / member | Status | Notes |
|---|---|---|
| `ObjectId`, `AnyObjectId`, `AbbreviatedObjectId` | supported, SHA-256 extended | See [SHA-256](#sha-256). |
| `ObjectId.isId(String)`, `ObjectId.fromString(String)` | partial | Behaviour difference: they accept 64 hex digits (a SHA-256 id), where JGit returns `false` / throws `InvalidObjectIdException`. Callers that use `isId` to tell a commit id from a branch name keep working for SHA-256 ids. |
| `ObjectFormat` (`SHA1`, `SHA256`, `getKey`, `getNumBytes`, `getStringLength`, `getAlgorithmIndex`, `newMessageDigest`, `newObjectDigest`, `fromKey`, `forStringLength`, `zeroId`, `getEmptyBlobId`, `getEmptyTreeId`) | supported, SHA-256 extended | New in JGit 8.0.0. In JGit, `SHA256.zeroId()`, `getEmptyBlobId()` and `getEmptyTreeId()` throw because its `ObjectId` holds 20 bytes; here they return the 64-hex ids. |
| `Config` (`get/set` String, Boolean, Int, Long, StringList; `getSubsections`, `getSections`, `getNames`, `unset`, `unsetSection`, base configs, `isMissing`) | supported | Pure Java; lookups, ordering and case rules match JGit. `getEnum`, `getTimeUnit`, `getRefSpecs`, `toText/fromText`, listeners, typed getters not supported. |
| `StoredConfig` (`load/save/clear`) | supported | |
| `ConfigConstants` | partial | The constants the subset needs, with JGit's values. |
| `Repository` | partial | `getConfig()`, `getDirectory()`, `getWorkTree()`, `isBare()`, `close()`. `getConfig()` layers the repository file over the user, system and JGit configs from `SystemReader`, like JGit. No `resolve`, `exactRef`, `findRef`, object readers. |
| `Ref` | partial | `getName()`, `isSymbolic()`, `getObjectId()`. |
| `PersonIdent` | partial | Name/email/instant/zone constructors and getters. |

### `org.eclipse.jgit.storage.file`, `org.eclipse.jgit.util`, `org.eclipse.jgit.errors`

| Type / member | Status | Notes |
|---|---|---|
| `FileBasedConfig(File, FS)`, `(Config, File, FS)`, `load/save/getFile/isOutdated` | supported | Reads and writes through libgit2's config parser, so comments and layout of untouched entries survive `save()`. Overriding `load()` works as in JGit. |
| `SystemReader.getInstance/setInstance`, `SystemReader.Delegate`, `openUserConfig/openSystemConfig/openJGitConfig`, `getUserConfig/getSystemConfig/getJGitConfig`, `getenv/getProperty/getHostname/getCurrentTime/now/getTimezone` | supported | Used for config layering and identities. libgit2 never runs auto-gc, so disabling `fetch.autoGC` through a `SystemReader` is honoured as a config value and has nothing else to switch off. |
| `FS.DETECTED`, `FS.detect`, `userHome/setUserHome` | partial | Only what config discovery needs. |
| `ConfigInvalidException`, `InvalidObjectIdException`, `RepositoryNotFoundException`, `TransportException` (errors), `UnsupportedCredentialItem`, `NoWorkTreeException` | supported | |

### `org.eclipse.jgit.transport`, `submodule`, `revwalk`, `dircache`

| Type / member | Status | Notes |
|---|---|---|
| `URIish` (parse, getters, `set*`, `toString`, `toPrivateString`, `toASCIIString`, `getHumanishName`, `equals/hashCode`) | supported | Same grammar as JGit: scp-like, scheme URLs, `file:` and local paths. |
| `RefSpec` (parse, getters, `setForceUpdate/setSource/setDestination`, `toString/equals`) | supported | `matchSource/expandFrom*` not supported. |
| `TagOpt` | supported | |
| `CredentialsProvider`, `UsernamePasswordCredentialsProvider`, `CredentialItem` (`Username`, `Password`, `StringType`, `CharArrayType`, `YesNoType`) | supported | Any provider answering `Username` + `Password` works with libgit2's user/password credential; SSH keys are not supported. |
| `RemoteConfig`, `FetchResult`, `PushResult` | partial | Name/URIs/fetch refspecs; results carry the URI only. |
| `SubmoduleStatus`, `SubmoduleStatusType` | supported | |
| `RevCommit` | partial | Id, `getId()`, `getFullMessage()`, `getShortMessage()`. Extends `ObjectId` directly (JGit goes through `ObjectIdOwnerMap.Entry`). |
| `DirCache` | partial | `getEntryCount()` only. |

## SHA-256

JGit's `AnyObjectId` is five `int` words, so it cannot hold a 32-byte id. Here an id is its raw bytes, 20 for SHA-1 and 32 for SHA-256; the format follows from the length.

- `name()`/`getName()` return 40 or 64 hex digits; `toString()` is `AnyObjectId[<hex>]`.
- `ObjectId.fromString(String)` and `ObjectId.isId(String)` accept 40 or 64 hex digits (JGit: 40 only).
- `AbbreviatedObjectId.isId/fromString` accept up to 64 digits (JGit: 40); `isComplete()` is true at 40 digits for SHA-1 ids and 64 for SHA-256 ids.
- `equals`, `compareTo(AnyObjectId)`, `hashCode` (bytes 4..7, as JGit), `abbreviate`, `startsWith`, `getByte(0..31)`, text output to `Writer`/`OutputStream`/`StringBuilder` work for both formats. A SHA-1 and a SHA-256 id are never equal; when the shorter is a prefix of the longer, the shorter sorts first.
- Methods whose contract is 20 raw bytes, 5 words or a 40-char buffer throw `com.marvinformatics.libgit4j.jgit.Sha256UnsupportedException` (an `UnsupportedOperationException`) for SHA-256 ids, naming the method and the id.

Signatures that cannot carry a SHA-256 id:

| Signature | Behaviour |
|---|---|
| `AnyObjectId.copyRawTo(byte[], int)`, `copyRawTo(int[], int)`, `copyRawTo(ByteBuffer)`, `copyRawTo(OutputStream)` | throws for SHA-256 |
| `AnyObjectId.copyTo(byte[], int)`, `copyTo(ByteBuffer)` | throws for SHA-256 (fixed 40-byte destination) |
| `AnyObjectId.copyTo(char[], Writer)`, `copyTo(char[], StringBuilder)` | throws for SHA-256 when the buffer is shorter than 64 chars |
| `AnyObjectId.compareTo(byte[], int)`, `compareTo(int[], int)` | throws for SHA-256 |
| `AbbreviatedObjectId.prefixCompare(byte[], int)`, `prefixCompare(int[], int)` | throws for abbreviations longer than 40 digits |
| `ObjectId.fromRaw(byte[])`, `fromRaw(byte[], int)`, `fromRaw(ByteBuffer)`, `fromRaw(int[])`, `fromRaw(int[], int)`, `fromString(byte[], int)`, `ObjectId.equals(byte[], int, byte[], int)`, `new ObjectId(int, int, int, int, int)` | SHA-1 only; there is no raw SHA-256 factory, use `fromString` |
| `ObjectId.zeroId()` | the SHA-1 zero id; use `ObjectFormat.SHA256.zeroId()` for SHA-256 |
| Java serialization of `ObjectId` | round-trips within libgit4j-jgit; not wire-compatible with JGit's serialized form |

## Tests

- `*CompatTest` (run by `mvn test`): each scenario is compiled once against the `org.eclipse.jgit` API and run twice, in a class loader holding only the pinned real JGit jars and in this module, and the observations must be equal. `IsolationTest` proves each side links to the intended jar.
- `*IT` (run by `mvn clean install -Pdev`): the same clone/fetch/checkout/submodule scenarios against repositories built by the git CLI, observed afterwards with the git CLI. `Sha256CloneIT` runs SHA-256 scenarios that only libgit4j-jgit can pass.
- `Sha256ObjectIdTest`: the SHA-256 id contract above.

## Build

This module is not listed in the parent pom; build it on its own with JDK 25 and Maven 4:

```sh
JAVA_HOME=~/.sdkman/candidates/java/25.0.4-tem mvn -f jgit/pom.xml test
JAVA_HOME=~/.sdkman/candidates/java/25.0.4-tem mvn -f jgit/pom.xml clean install -Pdev
```

Until the libgit4j `api` module is published, `src/core-stub/java` holds the planned API shape with every method throwing `UnsupportedOperationException`; the integration tests fail on it and name the missing calls.
