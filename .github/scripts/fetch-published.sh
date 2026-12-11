#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 5 ]]; then
  echo "usage: $0 <central|github-packages> <dir> <groupId> <artifactId> <version>" >&2
  echo "  downloads the version's .jar, -sources.jar, -javadoc.jar and .pom from that registry into dir;" >&2
  echo "  from Central each must carry a valid signature by the release key, from GitHub Packages it needs" >&2
  echo "  GITHUB_TOKEN and GITHUB_REPOSITORY" >&2
  exit 2
fi

registry="$1" dir="$2" group="$3" artifact="$4" version="$5"
signing_key=B1EA4447FF33A22FCB78025A1CF2EDF989937CEA
path="${group//.//}/${artifact}/${version}/${artifact}-${version}"
case "${registry}" in
  central)
    base="https://repo1.maven.org/maven2/${path}"
    auth=()
    export GNUPGHOME="${RUNNER_TEMP:-/tmp}/fetch-published-gnupg"
    install -d -m 700 "${GNUPGHOME}"
    gpg --batch --keyserver hkps://keys.openpgp.org --recv-keys "${signing_key}"
    ;;
  github-packages)
    : "${GITHUB_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
    base="https://maven.pkg.github.com/${GITHUB_REPOSITORY}/${path}"
    auth=(-u "token:${GITHUB_TOKEN}")
    ;;
  *)
    echo "unknown registry ${registry}; expected central or github-packages" >&2
    exit 2
    ;;
esac

mkdir -p "${dir}"
signatures="$(mktemp -d)"
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  file="${dir}/${artifact}-${version}${suffix}"
  curl -sfL --retry 3 "${auth[@]}" -o "${file}" "${base}${suffix}"
  if [[ "${registry}" == central ]]; then
    signature="${signatures}/${artifact}-${version}${suffix}.asc"
    curl -sfL --retry 3 -o "${signature}" "${base}${suffix}.asc"
    if ! gpg --batch --status-fd 1 --verify "${signature}" "${file}" 2> /dev/null \
        | awk -v key="${signing_key}" '$2 == "VALIDSIG" && $NF == key { found = 1 } END { exit !found }'; then
      echo "::error::${artifact}-${version}${suffix} on Maven Central has no valid signature by ${signing_key}." >&2
      exit 1
    fi
  fi
done
echo "fetched ${group}:${artifact}:${version} from ${registry}"
