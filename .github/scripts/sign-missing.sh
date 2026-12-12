#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "usage: $0 <dir> <artifactId> <version>" >&2
  echo "  signs each of the version's .jar, -sources.jar, -javadoc.jar and .pom in dir that has no .asc yet," >&2
  echo "  then verifies all four signatures; signing only what is unsigned keeps one signature per file on" >&2
  echo "  every registry; needs GPG_PRIVATE_KEY when a file is unsigned (GPG_PASSPHRASE may be empty)" >&2
  exit 2
fi

dir="$1" artifact="$2" version="$3"
unsigned=()
for suffix in .jar -sources.jar -javadoc.jar .pom; do
  file="${dir}/${artifact}-${version}${suffix}"
  test -f "${file}" || { echo "missing ${file}" >&2; exit 1; }
  test -f "${file}.asc" || unsigned+=("${file}")
done

if [[ ${#unsigned[@]} -gt 0 ]]; then
  : "${GPG_PRIVATE_KEY:?}"
  GNUPGHOME="$(mktemp -d)"
  export GNUPGHOME
  gpg --batch --quiet --import <<< "${GPG_PRIVATE_KEY}"
  for file in "${unsigned[@]}"; do
    gpg --batch --pinentry-mode loopback --passphrase "${GPG_PASSPHRASE:-}" --armor --detach-sign "${file}"
    echo "signed $(basename "${file}")"
  done
fi
"$(dirname "$0")/verify-signatures.sh" "${dir}" "${artifact}" "${version}"
