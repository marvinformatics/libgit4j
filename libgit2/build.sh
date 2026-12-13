#!/usr/bin/env bash
set -euo pipefail
echo "Building libgit2 for ${1:-this host}"

module_dir="$(cd "$(dirname "$0")" && pwd)"
source_dir="${module_dir}/libgit2"
work_dir="${module_dir}/target/cmake"
deps_dir="${module_dir}/target/deps"

common_options=(
  -DCMAKE_BUILD_TYPE=Release
  -DBUILD_SHARED_LIBS=ON
  -DBUILD_TESTS=OFF
  -DBUILD_CLI=OFF
  -DBUILD_EXAMPLES=OFF
  -DUSE_SSH=libssh2
  -DHAVE_LIBSSH2_MEMORY_CREDENTIALS=ON
  -DUSE_COMPRESSION=builtin
  -DUSE_REGEX=builtin
  -DUSE_HTTP_PARSER=builtin
)

openssl_options=(no-shared no-tests no-docs no-apps no-legacy no-autoload-config)

libssh2_options=(
  -DCMAKE_BUILD_TYPE=Release
  -DBUILD_SHARED_LIBS=OFF
  -DBUILD_STATIC_LIBS=ON
  -DBUILD_EXAMPLES=OFF
  -DBUILD_TESTING=OFF
  -DCRYPTO_BACKEND=OpenSSL
  -DOPENSSL_USE_STATIC_LIBS=TRUE
  -DENABLE_ZLIB_COMPRESSION=OFF
)

usage() {
  echo "usage: $0 [linux-x86_64|linux-aarch64|linux-musl-x86_64|linux-musl-aarch64]" >&2
  echo "  without a classifier, builds for the host: Linux in a manylinux container, macOS and Windows with the" >&2
  echo "  host toolchain; the linux-musl classifiers build in a musllinux container" >&2
  exit 2
}

build_linux() {
  local classifier="$1" platform libc=gnu
  case "${classifier}" in
    linux-x86_64) platform=linux/amd64 ;;
    linux-aarch64) platform=linux/arm64 ;;
    linux-musl-x86_64) platform=linux/amd64 libc=musl ;;
    linux-musl-aarch64) platform=linux/arm64 libc=musl ;;
    *) usage ;;
  esac
  docker buildx build \
    --platform "${platform}" \
    --build-arg "LIBC=${libc}" \
    --progress plain \
    --output "type=local,dest=${module_dir}/build/${classifier}" \
    "${module_dir}"
}

dockerfile_arg() {
  sed -n "s/^ARG $1=//p" "${module_dir}/Dockerfile"
}

fetch_source() {
  local name="$1" url="$2" sha256="$3" archive="${deps_dir}/$1.tar.gz"
  rm -rf "${deps_dir:?}/src/${name}"
  mkdir -p "${deps_dir}/src/${name}"
  curl -fsSL --retry 3 -o "${archive}" "${url}"
  if command -v sha256sum > /dev/null; then
    sha256sum -c - <<< "${sha256}  ${archive}"
  else
    shasum -a 256 -c - <<< "${sha256}  ${archive}"
  fi
  tar -xzf "${archive}" -C "${deps_dir}/src/${name}" --strip-components=1
}

fetch_dependencies() {
  local openssl libssh2
  openssl="$(dockerfile_arg OPENSSL_VERSION)"
  libssh2="$(dockerfile_arg LIBSSH2_VERSION)"
  fetch_source openssl "https://github.com/openssl/openssl/releases/download/openssl-${openssl}/openssl-${openssl}.tar.gz" \
    "$(dockerfile_arg OPENSSL_SHA256)"
  fetch_source libssh2 "https://github.com/libssh2/libssh2/releases/download/libssh2-${libssh2}/libssh2-${libssh2}.tar.gz" \
    "$(dockerfile_arg LIBSSH2_SHA256)"
}

native_path() {
  if command -v cygpath > /dev/null; then
    cygpath -m "$1"
  else
    printf '%s' "$1"
  fi
}

build_libssh2() {
  local check="$1" deps
  shift
  deps="$(native_path "${deps_dir}")"
  CFLAGS=-DLIBSSH2_NO_RSA_SHA1 cmake -S "${deps}/src/libssh2" -B "${deps}/build/libssh2" "${libssh2_options[@]}" \
    -DCMAKE_INSTALL_PREFIX="${deps}/libssh2" -DCMAKE_INSTALL_LIBDIR=lib -DOPENSSL_ROOT_DIR="${deps}/openssl" "$@"
  cmake --build "${deps}/build/libssh2" --config Release --parallel
  cmake --install "${deps}/build/libssh2" --config Release
  cmake -S "$(native_path "${module_dir}")/src/build/libssh2-check" -B "${deps}/build/libssh2-check" \
    -DCMAKE_BUILD_TYPE=Release -DCMAKE_PREFIX_PATH="${deps}/libssh2" -DOPENSSL_ROOT_DIR="${deps}/openssl" \
    -DOPENSSL_USE_STATIC_LIBS=TRUE "$@"
  cmake --build "${deps}/build/libssh2-check" --config Release
  "${deps_dir}/build/libssh2-check/${check}"
}

configure_libgit2() {
  PKG_CONFIG_PATH='' PKG_CONFIG_LIBDIR="${deps_dir}/no-pkg-config" \
    cmake -S "${source_dir}" -B "${work_dir}" "${common_options[@]}" "$@"
}

build_macos() {
  local classifier target
  case "$(uname -m)" in
    arm64) classifier=macos-aarch64 target=darwin64-arm64-cc ;;
    x86_64) classifier=macos-x86_64 target=darwin64-x86_64-cc ;;
    *) usage ;;
  esac
  fetch_dependencies
  (
    cd "${deps_dir}/src/openssl"
    ./Configure "${target}" --prefix="${deps_dir}/openssl" --libdir=lib "${openssl_options[@]}" -mmacosx-version-min=11.0
    make -j"$(sysctl -n hw.ncpu)" build_libs
    make install_dev
  )
  build_libssh2 libssh2-check -DCMAKE_OSX_DEPLOYMENT_TARGET=11.0
  configure_libgit2 \
    -DCMAKE_OSX_DEPLOYMENT_TARGET=11.0 \
    -DUSE_HTTPS=SecureTransport \
    -DUSE_AUTH_NEGOTIATE=ON \
    -DLIBSSH2_INCLUDE_DIR="${deps_dir}/libssh2/include" \
    -DLIBSSH2_LIBRARY="${deps_dir}/libssh2/lib/libssh2.a;${deps_dir}/openssl/lib/libssl.a;${deps_dir}/openssl/lib/libcrypto.a" \
    -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-exported_symbol,_git_* -Wl,-exported_symbol,_giterr_*"
  cmake --build "${work_dir}" --config Release --parallel
  local build_version
  build_version="$(vtool -show-build "${work_dir}/libgit2.dylib")"
  echo "${build_version}"
  grep -q 'minos 11\.0$' <<< "${build_version}" || { echo "libgit2.dylib does not target macOS 11.0" >&2; exit 1; }
  install_output "${classifier}" "${work_dir}/libgit2.dylib" libgit2.dylib
}

build_openssl_windows() {
  local target="$1" vcvars_arch="$2" perl='C:\Strawberry\perl\bin\perl.exe' vs script
  [[ -x "$(cygpath -u "${perl}")" ]] || { echo "OpenSSL needs Strawberry Perl at ${perl}" >&2; exit 1; }
  vs="$("/c/Program Files (x86)/Microsoft Visual Studio/Installer/vswhere.exe" -latest -products '*' -property installationPath)"
  script="${deps_dir}/build-openssl.bat"
  mkdir -p "${deps_dir}"
  printf '%s\r\n' \
    "call \"${vs}\\VC\\Auxiliary\\Build\\vcvarsall.bat\" ${vcvars_arch} || exit /b 1" \
    "cd /d \"$(cygpath -w "${deps_dir}/src/openssl")\" || exit /b 1" \
    "\"${perl}\" Configure ${target} no-asm --prefix=\"$(cygpath -w "${deps_dir}/openssl")\" --libdir=lib ${openssl_options[*]} || exit /b 1" \
    "nmake /nologo build_libs || exit /b 1" \
    "nmake /nologo install_dev || exit /b 1" > "${script}"
  cmd //c "$(cygpath -w "${script}")"
}

build_windows() {
  local classifier arch target vcvars_arch deps
  case "${RUNNER_ARCH:-${PROCESSOR_ARCHITECTURE:-}}" in
    X64 | AMD64) classifier=windows-x86_64 arch=x64 target=VC-WIN64A vcvars_arch=x64 ;;
    ARM64) classifier=windows-aarch64 arch=ARM64 target=VC-WIN64-ARM vcvars_arch=arm64 ;;
    *) usage ;;
  esac
  fetch_dependencies
  build_openssl_windows "${target}" "${vcvars_arch}"
  build_libssh2 Release/libssh2-check.exe -A "${arch}" \
    -DCMAKE_POLICY_DEFAULT_CMP0091=NEW -DCMAKE_MSVC_RUNTIME_LIBRARY=MultiThreaded -DOPENSSL_MSVC_STATIC_RT=TRUE
  deps="$(cygpath -m "${deps_dir}")"
  configure_libgit2 \
    -A "${arch}" \
    -DUSE_HTTPS=WinHTTP \
    -DLIBSSH2_INCLUDE_DIR="${deps}/libssh2/include" \
    -DLIBSSH2_LIBRARY:STRING="${deps}/libssh2/lib/libssh2.lib;${deps}/openssl/lib/libssl.lib;${deps}/openssl/lib/libcrypto.lib;crypt32;ws2_32;bcrypt;user32;advapi32"
  cmake --build "${work_dir}" --config Release --parallel
  install_output "${classifier}" "${work_dir}/Release/git2.dll" git2.dll
}

install_output() {
  local classifier="$1" library="$2" name="$3" out
  out="${module_dir}/build/${classifier}"
  mkdir -p "${out}"
  cp -L "${library}" "${out}/${name}"
  cp "${source_dir}/COPYING" "${out}/COPYING"
  cp "${deps_dir}/src/openssl/LICENSE.txt" "${out}/OPENSSL-LICENSE.txt"
  cp "${deps_dir}/src/libssh2/COPYING" "${out}/LIBSSH2-COPYING"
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
      x86_64) build_linux linux-x86_64 ;;
      aarch64) build_linux linux-aarch64 ;;
      *) usage ;;
    esac
    ;;
  Darwin) build_macos ;;
  MINGW* | MSYS* | CYGWIN*) build_windows ;;
  *) usage ;;
esac
