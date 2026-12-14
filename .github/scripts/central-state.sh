#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  prints published, in-progress or absent: what the Central Publisher API says about that version," >&2
  echo "  published if Central has it, in-progress if a deployment of it is still being validated or" >&2
  echo "  published, absent otherwise. It asks the authenticated Publisher API rather than Maven Central's" >&2
  echo "  directory pages, which answer GitHub's runners with HTTP 429 for versions Central lacks; fails on" >&2
  echo "  any error rather than guessing; needs CENTRAL_TOKEN_USERNAME and CENTRAL_TOKEN_PASSWORD" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
: "${CENTRAL_TOKEN_USERNAME:?}" "${CENTRAL_TOKEN_PASSWORD:?}"
. "$(dirname "$0")/registry-curl.sh"
api=https://central.sonatype.com/api/v1/publisher
auth="Authorization: Bearer $(printf '%s:%s' "${CENTRAL_TOKEN_USERNAME}" "${CENTRAL_TOKEN_PASSWORD}" | base64 -w0)"

published="$(registry_curl -sS --fail-with-body -G -H "${auth}" --data-urlencode "namespace=${group}" \
  --data-urlencode "name=${artifact}" --data-urlencode "version=${version}" "${api}/published" | jq -r .published)"
case "${published}" in
  true)
    echo published
    exit 0
    ;;
  false) ;;
  *)
    echo "::error::The Central Publisher API answered published=${published} for ${group}:${artifact}:${version}." >&2
    exit 1
    ;;
esac

path="${group//.//}/${artifact}/${version}/"
states=""
page=0
page_count=1
while ((page < page_count)); do
  listing="$(registry_curl -sS --fail-with-body -G -H "${auth}" --data-urlencode "namespace=${group}" \
    --data-urlencode "deploymentName=${artifact}-${version}" --data-urlencode "page=${page}" \
    --data-urlencode size=100 "${api}/deployments")"
  page_count="$(jq -er .pageCount <<< "${listing}")"
  states+="$(jq -r --arg path "${path}" \
    '.deployments[] | select(any(.deploymentComponents[]?; .path == $path)) | "\(.deploymentState) \(.deploymentId)"' \
    <<< "${listing}")"$'\n'
  page=$((page + 1))
done

if grep -q '^PUBLISHED ' <<< "${states}"; then
  echo published
elif grep -qv -e '^FAILED ' -e '^$' <<< "${states}"; then
  echo "::warning::A Central deployment of ${group}:${artifact}:${version} has not finished: $(grep -v -e '^FAILED ' -e '^$' <<< "${states}" | tr '\n' ' ')" >&2
  echo in-progress
else
  echo absent
fi
