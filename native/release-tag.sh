#!/usr/bin/env bash
set -euo pipefail

pom="${1:-$(cd "$(dirname "$0")/.." && pwd)/pom.xml}"

property() {
  sed -n "s:.*<$1>\(.*\)</$1>.*:\1:p" "${pom}"
}

version="$(property libgit2.version)"
build="$(property libgit2.build)"
if [[ -z "${version}" || -z "${build}" ]]; then
  exit 0
fi
echo "libgit2-${version}-${build}"
