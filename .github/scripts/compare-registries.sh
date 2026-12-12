#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <groupId> <artifactId> <version>" >&2
  echo "  downloads the version's .jar, -sources.jar, -javadoc.jar and .pom and their .asc from Maven Central" >&2
  echo "  and GitHub Packages, and fails unless both serve the same bytes for each, every signature is valid, and" >&2
  echo "  every .md5, .sha1 and .sha256 either serves holds its file's digest; Central must serve the .md5 and" >&2
  echo "  .sha1 of the four files, GitHub Packages all three for all eight; prints a table of the files, also to" >&2
  echo "  GITHUB_STEP_SUMMARY when set; needs GITHUB_TOKEN and GITHUB_REPOSITORY. CENTRAL_CACHE is a directory that" >&2
  echo "  keeps Central's file list and the files downloaded, as Central never changes a published version; Central" >&2
  echo "  is asked for the list only when the directory lacks it, and for a listed file only when it lacks that file" >&2
  exit 2
fi

group="$1" artifact="$2" version="$3"
: "${GITHUB_TOKEN:?}" "${GITHUB_REPOSITORY:?}"
. "$(dirname "$0")/registry-curl.sh"
path="${group//.//}/${artifact}/${version}/${artifact}-${version}"
central="https://repo1.maven.org/maven2/${path}"
github_packages="https://maven.pkg.github.com/${GITHUB_REPOSITORY}/${path}"
work="$(mktemp -d)"
central_dir="${CENTRAL_CACHE:-${work}/central}"
mkdir -p "${central_dir}" "${work}/github-packages"
central_listing="${central_dir}/.central-files"
if [[ ! -f "${central_listing}" ]]; then
  "$(dirname "$0")/central-files.sh" "${group}" "${artifact}" "${version}" > "${work}/central-files"
  mv "${work}/central-files" "${central_listing}"
fi
central_files="$(< "${central_listing}")"
problems="${work}/problems"
touch "${problems}"

problem() {
  echo "::error::$*" >> "${problems}"
}

copy() {
  local registry="$1" file="$2"
  if [[ "${registry}" == central ]]; then
    echo "${central_dir}/${artifact}-${version}${file}"
  else
    echo "${work}/github-packages/${artifact}-${version}${file}"
  fi
}

fetch() {
  local registry="$1" file="$2" target download status
  target="$(copy "${registry}" "${file}")"
  if [[ "${registry}" == github-packages ]]; then
    registry_curl -sL -u "token:${GITHUB_TOKEN}" -o "${target}" -w '%{http_code}' "${github_packages}${file}"
    return
  fi
  if ! grep -qxF "${artifact}-${version}${file}" <<< "${central_files}"; then
    echo 404
  elif [[ -f "${target}" ]]; then
    echo 200
  else
    download="$(mktemp)"
    status="$(registry_curl -sL -o "${download}" -w '%{http_code}' "${central}${file}")"
    if [[ "${status}" == 200 ]]; then
      mv "${download}" "${target}"
    else
      rm -f "${download}"
    fi
    echo "${status}"
  fi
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
  served="$(tr -d '[:space:]' < "$(copy "${registry}" "${file}.${algorithm}")")"
  expected="$("${algorithm}sum" "$(copy "${registry}" "${file}")" | cut -d' ' -f1)"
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
    if ! cmp -s "${central_dir}/${name}" "${work}/github-packages/${name}"; then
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
    sha256="$(sha256sum "${central_dir}/${name}" | cut -d' ' -f1)"
    table+=$'\n'"| ${name} | ${sha256} | ${bytes} | $(IFS=/; echo "${central_digests[*]}") | $(IFS=/; echo "${github_packages_digests[*]}") |"
  done
done

for registry in central github-packages; do
  if ! "$(dirname "$0")/verify-signatures.sh" "$(dirname "$(copy "${registry}" .pom)")" "${artifact}" "${version}"; then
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
