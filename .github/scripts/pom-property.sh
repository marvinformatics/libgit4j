#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 1 || $# -gt 2 ]]; then
  echo "usage: $0 <property> [pom.xml]" >&2
  exit 2
fi

value="$(sed -n "s:.*<$1>\(.*\)</$1>.*:\1:p" "${2:-pom.xml}" | head -1)"
if [[ -z "${value}" ]]; then
  echo "$0: no <$1> in ${2:-pom.xml}" >&2
  exit 1
fi
echo "${value}"
