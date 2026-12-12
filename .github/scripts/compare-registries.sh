#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  downloads the version's .jar, -sources.jar, -javadoc.jar and .pom and their .asc from Maven Central" >&2
  echo "  and GitHub Packages, and fails unless both serve the same bytes for each, every signature is valid, and" >&2
  echo "  every .md5, .sha1 and .sha256 either serves holds its file's digest; Central must serve the .md5 and" >&2
  echo "  .sha1 of the four files, GitHub Packages all three for all eight; prints a table of the files, also to" >&2
  echo "  GITHUB_STEP_SUMMARY when set; needs GITHUB_TOKEN and GITHUB_REPOSITORY" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
: "${GITHUB_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
path="${group//.//}/${artifact}/${version}/${artifact}-${version}"
central="https://repo1.maven.org/maven2/${path}"
github_packages="https://maven.pkg.github.com/${GITHUB_REPOSITORY}/${path}"
work="$(mktemp -d)"
mkdir "${work}/central" "${work}/github-packages"
problems="${work}/problems"
touch "${problems}"

problem() {
  echo "::error::$*" >> "${problems}"
}

fetch() {
  local registry="$1" file="$2" url
  local auth=()
  if [[ "${registry}" == central ]]; then
    url="${central}${file}"
  else
    url="${github_packages}${file}"
    auth=(-u "token:${GITHUB_TOKEN}")
  fi
  curl -sL --retry 3 "${auth[@]}" -o "${work}/${registry}/${artifact}-${version}${file}" -w '%{http_code}' "${url}"
}

check_digest() {
  local registry="$1" file="$2" algorithm="$3" required="$4" status served expected
  status="$(fetch "${registry}" "${file}.${algorithm}")"
  if [[ "${status}" == 404 && "${required}" == false ]]; then
    echo "none"
    return
  fi
  if [[ "${status}" != 200 ]]; then
    problem "${registry} answers HTTP ${status} for ${file}.${algorithm}"
    echo "HTTP ${status}"
    return
  fi
  served="$(tr -d '[:space:]' < "${work}/${registry}/${artifact}-${version}${file}.${algorithm}")"
  expected="$("${algorithm}sum" "${work}/${registry}/${artifact}-${version}${file}" | cut -d' ' -f1)"
  if [[ "${served}" != "${expected}" ]]; then
    problem "${registry}'s ${file}.${algorithm} holds ${served}, not ${expected}"
    echo "wrong"
  else
    echo "ok"
  fi
}

table="| file | sha256 | bytes | Central md5/sha1/sha256 | GitHub Packages md5/sha1/sha256 |"$'\n'"|---|---|---|---|---|"
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  for file in "${suffix}" "${suffix}.asc"; do
    name="${artifact}-${version}${file}"
    central_status="$(fetch central "${file}")"
    github_packages_status="$(fetch github-packages "${file}")"
    if [[ "${central_status}" != 200 || "${github_packages_status}" != 200 ]]; then
      problem "${name}: Central answers HTTP ${central_status}, GitHub Packages HTTP ${github_packages_status}"
      table+=$'\n'"| ${name} | | missing | | |"
      continue
    fi
    bytes=identical
    if ! cmp -s "${work}/central/${name}" "${work}/github-packages/${name}"; then
      bytes=different
      problem "${name} differs between the registries"
    fi
    central_required=false
    [[ "${file}" != *.asc ]] && central_required=true
    central_digests=() github_packages_digests=()
    for algorithm in md5 sha1 sha256; do
      required="${central_required}"
      [[ "${algorithm}" == sha256 ]] && required=false
      central_digests+=("$(check_digest central "${file}" "${algorithm}" "${required}")")
      github_packages_digests+=("$(check_digest github-packages "${file}" "${algorithm}" true)")
    done
    sha256="$(sha256sum "${work}/central/${name}" | cut -d' ' -f1)"
    table+=$'\n'"| ${name} | ${sha256} | ${bytes} | $(IFS=/; echo "${central_digests[*]}") | $(IFS=/; echo "${github_packages_digests[*]}") |"
  done
done

for registry in central github-packages; do
  if ! "$(dirname "$0")/verify-signatures.sh" "${work}/${registry}" "${artifact}" "${version}"; then
    problem "${registry} has an invalid signature"
  fi
done

echo "${table}"
if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
  printf '### %s:%s:%s\n\n%s\n' "${group}" "${artifact}" "${version}" "${table}" >> "${GITHUB_STEP_SUMMARY}"
fi
if [[ -s "${problems}" ]]; then
  cat "${problems}" >&2
  exit 1
fi
echo "Maven Central and GitHub Packages serve the same ${group}:${artifact}:${version}"
