#!/usr/bin/env bash
set -euo pipefail

module_dir="$(cd "$(dirname "$0")" && pwd)"
source_dir="${module_dir}/libgit2"
work_dir="${module_dir}/target/cmake"

common_options=(
  -DCMAKE_BUILD_TYPE=Release
  -DBUILD_SHARED_LIBS=ON
  -DBUILD_TESTS=OFF
  -DBUILD_CLI=OFF
  -DBUILD_EXAMPLES=OFF
  -DUSE_SSH=exec
  -DUSE_COMPRESSION=builtin
  -DUSE_REGEX=builtin
  -DUSE_HTTP_PARSER=builtin
  -DUSE_AUTH_NEGOTIATE=OFF
)

usage() {
  echo "usage: $0 [linux/amd64|linux/arm64]" >&2
  echo "  without a platform, builds for the host: Linux in a manylinux container, macOS and Windows with the host toolchain" >&2
  exit 2
}

build_linux() {
  local platform="$1" classifier
  case "${platform}" in
    linux/amd64) classifier=linux-x86_64 ;;
    linux/arm64) classifier=linux-aarch64 ;;
    *) usage ;;
  esac
  docker buildx build \
    --platform "${platform}" \
    --progress plain \
    --output "type=local,dest=${module_dir}/build/${classifier}" \
    "${module_dir}"
}

build_macos() {
  local classifier
  case "$(uname -m)" in
    arm64) classifier=macos-aarch64 ;;
    x86_64) classifier=macos-x86_64 ;;
    *) usage ;;
  esac
  cmake -S "${source_dir}" -B "${work_dir}" "${common_options[@]}" \
    -DCMAKE_OSX_DEPLOYMENT_TARGET=11.0 \
    -DUSE_HTTPS=SecureTransport
  cmake --build "${work_dir}" --config Release --parallel
  local build_version
  build_version="$(vtool -show-build "${work_dir}/libgit2.dylib")"
  echo "${build_version}"
  grep -q 'minos 11\.0$' <<< "${build_version}" || { echo "libgit2.dylib does not target macOS 11.0" >&2; exit 1; }
  install_output "${classifier}" "${work_dir}/libgit2.dylib" libgit2.dylib
}

build_windows() {
  local classifier arch
  case "${RUNNER_ARCH:-${PROCESSOR_ARCHITECTURE:-}}" in
    X64 | AMD64) classifier=windows-x86_64 arch=x64 ;;
    ARM64) classifier=windows-aarch64 arch=ARM64 ;;
    *) usage ;;
  esac
  cmake -S "${source_dir}" -B "${work_dir}" "${common_options[@]}" \
    -A "${arch}" \
    -DUSE_HTTPS=WinHTTP
  cmake --build "${work_dir}" --config Release --parallel
  install_output "${classifier}" "${work_dir}/Release/git2.dll" git2.dll
}

install_output() {
  local classifier="$1" library="$2" name="$3" out
  out="${module_dir}/build/${classifier}"
  mkdir -p "${out}"
  cp -L "${library}" "${out}/${name}"
  cp "${source_dir}/COPYING" "${out}/COPYING"
}

if [[ $# -gt 1 ]]; then
  usage
fi

if [[ $# -eq 1 ]]; then
  build_linux "$1"
  exit 0
fi

case "$(uname -s)" in
  Linux)
    case "$(uname -m)" in
      x86_64) build_linux linux/amd64 ;;
      aarch64) build_linux linux/arm64 ;;
      *) usage ;;
    esac
    ;;
  Darwin) build_macos ;;
  MINGW* | MSYS* | CYGWIN*) build_windows ;;
  *) usage ;;
esac
