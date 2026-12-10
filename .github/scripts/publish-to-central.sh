#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 4 ]]; then
  echo "usage: $0 <dir with the artifact's .jar, -sources.jar, -javadoc.jar and .pom> <groupId> <artifactId> <version>" >&2
  echo "  signs the files as they are and publishes them through the Central Publisher API;" >&2
  echo "  needs CENTRAL_TOKEN_USERNAME, CENTRAL_TOKEN_PASSWORD and an imported signing key (GPG_PASSPHRASE may be empty)" >&2
  exit 2
fi

files="$1" group="$2" artifact="$3" version="$4"
: "${CENTRAL_TOKEN_USERNAME:?}" "${CENTRAL_TOKEN_PASSWORD:?}"
api=https://central.sonatype.com/api/v1/publisher
auth="Authorization: Bearer $(printf '%s:%s' "${CENTRAL_TOKEN_USERNAME}" "${CENTRAL_TOKEN_PASSWORD}" | base64 -w0)"

published="$(curl -sS --fail-with-body -H "${auth}" "${api}/published?namespace=${group}&name=${artifact}&version=${version}" | jq -r .published)"
if [[ "${published}" == true ]]; then
  echo "${group}:${artifact}:${version} is already published on Maven Central"
  exit 0
fi

bundle="$(mktemp -d)"
layout="${bundle}/${group//.//}/${artifact}/${version}"
mkdir -p "${layout}"
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  file="${files}/${artifact}-${version}${suffix}"
  test -f "${file}" || { echo "missing ${file}" >&2; exit 1; }
  cp "${file}" "${layout}/"
done
for file in "${layout}"/*; do
  gpg --batch --yes --pinentry-mode loopback --passphrase "${GPG_PASSPHRASE:-}" --armor --detach-sign "${file}"
  gpg --batch --verify "${file}.asc" "${file}"
  md5sum "${file}" | cut -d' ' -f1 > "${file}.md5"
  sha1sum "${file}" | cut -d' ' -f1 > "${file}.sha1"
done
(cd "${bundle}" && zip -qr bundle.zip "${group%%.*}")

deployment="$(curl -sS --fail-with-body -H "${auth}" \
  --form "bundle=@${bundle}/bundle.zip" \
  "${api}/upload?publishingType=AUTOMATIC&name=${artifact}-${version}")"
echo "deployment ${deployment}"

for _ in $(seq 1 120); do
  state="$(curl -sS --fail-with-body -X POST -H "${auth}" "${api}/status?id=${deployment}" | jq -r .deploymentState)"
  echo "deployment ${deployment}: ${state}"
  case "${state}" in
    PUBLISHED) exit 0 ;;
    FAILED)
      curl -sS -X POST -H "${auth}" "${api}/status?id=${deployment}" | jq .errors >&2
      exit 1
      ;;
  esac
  sleep 30
done
echo "deployment ${deployment} was not published within an hour" >&2
exit 1
