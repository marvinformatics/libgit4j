#!/usr/bin/env bash
set -euo pipefail

dockerfile="${1:-.github/alpine/Dockerfile}"
release="$(sed -n 's/^FROM .*-alpine-\([0-9]*\.[0-9]*\)@.*/\1/p' "${dockerfile}")"
if [[ -z "${release}" ]]; then
  echo "$0: no Alpine release in the FROM line of ${dockerfile}" >&2
  exit 1
fi

index="$(mktemp)"
trap 'rm -f "${index}"' EXIT
for repository in main community; do
  for arch in x86_64 aarch64; do
    curl -fsSL "https://dl-cdn.alpinelinux.org/alpine/v${release}/${repository}/${arch}/APKINDEX.tar.gz" \
      | tar -xzO APKINDEX \
      | awk -v arch="${arch}" '/^P:/ {name = substr($0, 3)} /^V:/ {print arch, name, substr($0, 3)}' >> "${index}"
  done
done

read -r -a pins <<<"$(sed -n 's/^RUN apk add --no-cache //p' "${dockerfile}")"
for pin in "${pins[@]}"; do
  name="${pin%%=*}"
  pinned="${pin#*=}"
  x86_64="$(awk -v name="${name}" '$1 == "x86_64" && $2 == name {print $3; exit}' "${index}")"
  aarch64="$(awk -v name="${name}" '$1 == "aarch64" && $2 == name {print $3; exit}' "${index}")"
  if [[ -z "${x86_64}" || "${x86_64}" != "${aarch64}" ]]; then
    echo "$0: Alpine ${release} has ${name} ${x86_64:-nowhere} on x86_64 and ${aarch64:-nowhere} on aarch64" >&2
    exit 1
  fi
  if [[ "${x86_64}" != "${pinned}" ]]; then
    echo "${name}: ${pinned} -> ${x86_64}"
    sed -i "s|\b${name}=${pinned}\b|${name}=${x86_64}|" "${dockerfile}"
  fi
done
