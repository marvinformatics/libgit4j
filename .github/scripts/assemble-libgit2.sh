#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]]; then
  echo "usage: $0 <dir with the native-<os>-<arch> and bindings-<os> artifacts of the native jobs>" >&2
  exit 2
fi

artifacts="$(cd "$1" && pwd)"
root="$(cd "$(dirname "$0")/../.." && pwd)"
module="${root}/libgit2"

mkdir -p "${module}/build" "${module}/target/bindings"
for dir in "${artifacts}"/native-*; do
  classifier="${dir##*/native-}"
  mkdir -p "${module}/build/${classifier}"
  cp -R "${dir}/." "${module}/build/${classifier}/"
done
for dir in "${artifacts}"/bindings-*; do
  os="${dir##*/bindings-}"
  mkdir -p "${module}/target/bindings/${os}"
  cp -R "${dir}/." "${module}/target/bindings/${os}/"
done

"${root}/mvnw" -B -ntp -f "${root}/pom.xml" -Plibgit2,release -pl libgit2 install -Dlibgit2.native.skip

version="$("${root}/.github/scripts/pom-property.sh" libgit2.version "${root}/pom.xml")-$("${root}/.github/scripts/pom-property.sh" libgit2.build "${root}/pom.xml")"
jar="${module}/target/libgit4j-libgit2-${version}.jar"
contents="$(unzip -l "${jar}")"
entries=(ffi/linux/Git2Impl.class ffi/macos/Git2Impl.class ffi/windows/Git2Impl.class)
for platform in linux-x86_64/libgit2.so linux-aarch64/libgit2.so linux-musl-x86_64/libgit2.so \
    linux-musl-aarch64/libgit2.so macos-x86_64/libgit2.dylib macos-aarch64/libgit2.dylib \
    windows-x86_64/git2.dll windows-aarch64/git2.dll; do
  entries+=("${platform}" "${platform%/*}/OPENSSL-LICENSE.txt" "${platform%/*}/LIBSSH2-COPYING")
done
for entry in "${entries[@]}"; do
  if ! grep -q "${entry}" <<<"${contents}"; then
    echo "libgit4j-libgit2 ${version} lacks ${entry}" >&2
    exit 1
  fi
done
echo "${jar}"
