#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 4 ]]; then
  echo "usage: $0 <dir with the artifact's .jar, -sources.jar, -javadoc.jar and .pom and their .asc> <groupId> <artifactId> <version>" >&2
  echo "  verifies the signatures and publishes the files as they are through the Central Publisher API, with" >&2
  echo "  .md5, .sha1 and .sha256 files in the format GitHub Packages serves, then waits until Maven Central" >&2
  echo "  serves the version; needs CENTRAL_TOKEN_USERNAME and CENTRAL_TOKEN_PASSWORD" >&2
  exit 2
fi

files="$1" group="$2" artifact="$3" version="$4"
: "${CENTRAL_TOKEN_USERNAME:?}" "${CENTRAL_TOKEN_PASSWORD:?}"
script_dir="$(dirname "$0")"
. "${script_dir}/registry-curl.sh"
"${script_dir}/verify-signatures.sh" "${files}" "${artifact}" "${version}"
api=https://central.sonatype.com/api/v1/publisher
auth="Authorization: Bearer $(printf '%s:%s' "${CENTRAL_TOKEN_USERNAME}" "${CENTRAL_TOKEN_PASSWORD}" | base64 -w0)"

on_central="$("${script_dir}/on-central.sh" "${group}" "${artifact}" "${version}")"
if [[ "${on_central}" == true ]]; then
  echo "${group}:${artifact}:${version} is already published on Maven Central"
  exit 0
fi

bundle="$(mktemp -d)"
layout="${bundle}/${group//.//}/${artifact}/${version}"
mkdir -p "${layout}"
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  cp "${files}/${artifact}-${version}${suffix}"{,.asc} "${layout}/"
done
for file in "${layout}"/*; do
  for algorithm in md5 sha1 sha256; do
    printf '%s' "$("${algorithm}sum" "${file}" | cut -d' ' -f1)" > "${file}.${algorithm}"
  done
done
(cd "${bundle}" && zip -qr bundle.zip "${group%%.*}")

deployment="$(curl -sS --fail-with-body -H "${auth}" \
  --form "bundle=@${bundle}/bundle.zip" --url-query publishingType=AUTOMATIC \
  --url-query "name=${artifact}-${version}" "${api}/upload")"
echo "deployment ${deployment}"

for _ in $(seq 1 120); do
  state="$(registry_curl -sS --fail-with-body -X POST -H "${auth}" --url-query "id=${deployment}" "${api}/status" \
    | jq -r .deploymentState)"
  echo "deployment ${deployment}: ${state}"
  case "${state}" in
    PUBLISHED) break ;;
    FAILED)
      registry_curl -sS -X POST -H "${auth}" --url-query "id=${deployment}" "${api}/status" | jq .errors >&2
      exit 1
      ;;
  esac
  sleep 30
done
if [[ "${state}" != PUBLISHED ]]; then
  echo "deployment ${deployment} was not published within an hour" >&2
  exit 1
fi

failure="$(mktemp)"
trap 'rm -f "${failure}"' EXIT
for _ in $(seq 1 60); do
  if central_files="$("${script_dir}/central-files.sh" "${group}" "${artifact}" "${version}" 2> "${failure}")"; then
    if grep -qxF "${artifact}-${version}.pom" <<< "${central_files}"; then
      echo "Maven Central serves ${group}:${artifact}:${version}"
      exit 0
    fi
  else
    echo "::notice::Not yet: $(sed 's/^::error:://' "${failure}" | tr '\n' ' ')"
  fi
  sleep 60
done
echo "::error::Maven Central does not serve ${group}:${artifact}:${version} an hour after publishing it. The Central Publisher API has it, so a re-run never uploads it again." >&2
exit 1
