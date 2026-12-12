#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 5 ]]; then
  echo "usage: $0 <central|github-packages> <dir> <groupId> <artifactId> <version>" >&2
  echo "  downloads the version's .jar, -sources.jar, -javadoc.jar and .pom, with the .asc signature of each" >&2
  echo "  the registry has, into dir; Central must have all four signatures, GitHub Packages may lack them all" >&2
  echo "  for versions published before they went there; GitHub Packages needs GITHUB_TOKEN and GITHUB_REPOSITORY" >&2
  exit 2
fi

registry="$1" dir="$2" group="$3" artifact="$4" version="$5"
. "$(dirname "$0")/registry-curl.sh"
path="${group//.//}/${artifact}/${version}/${artifact}-${version}"
case "${registry}" in
  central)
    base="https://repo1.maven.org/maven2/${path}"
    auth=()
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
signatures=0
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  file="${dir}/${artifact}-${version}${suffix}"
  registry_curl -sfL "${auth[@]}" -o "${file}" "${base}${suffix}"
  status="$(registry_curl -sL "${auth[@]}" -o "${file}.asc" -w '%{http_code}' "${base}${suffix}.asc")"
  case "${status}" in
    200) signatures=$((signatures + 1)) ;;
    404) rm "${file}.asc" ;;
    *)
      echo "::error::${registry} answered HTTP ${status} for $(basename "${file}").asc." >&2
      exit 1
      ;;
  esac
done
if [[ "${signatures}" == 4 ]]; then
  "$(dirname "$0")/verify-signatures.sh" "${dir}" "${artifact}" "${version}"
elif [[ "${registry}" == central || "${signatures}" != 0 ]]; then
  echo "::error::${registry} has ${signatures} of the 4 signatures of ${group}:${artifact}:${version}." >&2
  exit 1
fi
echo "fetched ${group}:${artifact}:${version} from ${registry}, with ${signatures} signatures"
