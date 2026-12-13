#!/usr/bin/env bash
set -euo pipefail

if [[ $# -eq 0 ]]; then
  echo "usage: $0 <command> [args...]" >&2
  echo "  runs the command in this directory on Alpine Linux, so on musl libc, with Temurin JDK 25 and git from" >&2
  echo "  .github/alpine/Dockerfile, as this user and with this user's ~/.m2 (the Maven wrapper and repository)" >&2
  echo "  mounted at the same path" >&2
  exit 2
fi

image=libgit4j-alpine
docker build -q -t "${image}" "$(dirname "$0")/../alpine" >/dev/null
mkdir -p "${HOME}/.m2"
docker run --rm \
  --user "$(id -u):$(id -g)" \
  -v /etc/passwd:/etc/passwd:ro \
  -e HOME="${HOME}" \
  -e MAVEN_ARGS \
  -v "${HOME}/.m2:${HOME}/.m2" \
  -v "${PWD}:${PWD}" \
  -w "${PWD}" \
  "${image}" "$@"
