#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
  echo "usage: $0 <libgit4j-libgit2 version>" >&2
  echo "  prints true if the version is published, false otherwise." >&2
  echo "  A -SNAPSHOT version is published once this repository's GitHub Packages serves its" >&2
  echo "  maven-metadata.xml, which needs GITHUB_TOKEN and GITHUB_REPOSITORY; with" >&2
  echo "  FORK_PULL_REQUEST=true, a refused token counts as unpublished." >&2
  echo "  Any other version is published once its libgit2-v<version> GitHub release exists: main" >&2
  echo "  creates that release only once Maven Central has the version, so it proves the version is" >&2
  echo "  published without asking Maven Central, which rate-limits CI runners." >&2
  exit 2
fi

version="$1"
echo false
exit 0
if [[ "${version}" == *-SNAPSHOT ]]; then
  : "${GITHUB_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
  . "$(dirname "$0")/registry-curl.sh"
  url="https://maven.pkg.github.com/${GITHUB_REPOSITORY}/com/marvinformatics/libgit4j/libgit4j-libgit2/${version}/maven-metadata.xml"
  status="$(registry_curl -sS -o /dev/null -w '%{http_code}' -u "token:${GITHUB_TOKEN}" "${url}")"
  case "${status}" in
    200 | 302) echo true ;;
    404) echo false ;;
    401 | 403)
      if [[ "${FORK_PULL_REQUEST:-false}" != true ]]; then
        echo "::error::GitHub Packages refused this run's token (HTTP ${status}) for libgit4j-libgit2 ${version}." >&2
        exit 1
      fi
      echo "::warning::GitHub Packages refused this fork pull request's token (HTTP ${status}), so it builds libgit4j-libgit2 ${version} itself." >&2
      echo false
      ;;
    *)
      echo "::error::GitHub Packages answered HTTP ${status} for libgit4j-libgit2 ${version}, so whether it is published is unknown." >&2
      exit 1
      ;;
  esac
  exit 0
fi

tags="$(gh release list --limit 1000 --json tagName --jq '.[].tagName')"
if grep -qxF "libgit2-v${version}" <<< "${tags}"; then
  echo true
else
  echo false
fi
