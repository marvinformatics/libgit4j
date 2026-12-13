#!/usr/bin/env bash
set -euo pipefail

hash="$(git ls-files --stage -- '*pom.xml' .mvn/maven.config .mvn/settings.xml \
  .mvn/wrapper/maven-wrapper.properties mvnw mvnw.cmd .github/actions/setup-build/action.yml | sha256sum | cut -d ' ' -f 1)"
echo "maven-repository-${hash}"
