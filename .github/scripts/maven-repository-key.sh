#!/usr/bin/env bash
set -euo pipefail

dependency_assembled="${1:-false}"
hash="$(git ls-files --stage -- '*pom.xml' .mvn/maven.config .mvn/settings.xml \
  .mvn/wrapper/maven-wrapper.properties mvnw mvnw.cmd .github/actions/setup-build/action.yml | sha256sum | cut -d ' ' -f 1)"
if [[ "${dependency_assembled}" == true ]]; then
  echo "maven-repository-${hash}-assembled"
else
  echo "maven-repository-${hash}"
fi
