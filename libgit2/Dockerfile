ARG LIBC=gnu

FROM quay.io/pypa/manylinux_2_28_x86_64:2026.12.11-1@sha256:a68affc83eb85ea2d53c3ae9a72166148da53633b0a0e78b09b4ada08d958f5e AS base-gnu-amd64
FROM quay.io/pypa/manylinux_2_28_aarch64:2026.12.09-1@sha256:dfe4867a17a887bb249f5a293a001e063c4a2a28b063b1a3a6d72f479cada460 AS base-gnu-arm64
FROM quay.io/pypa/musllinux_1_2_x86_64:2026.12.09-1@sha256:dda7de39913af3c23f545dac5f73eca70a05ca8b030f518c587f8abd740ee3d0 AS base-musl-amd64
FROM quay.io/pypa/musllinux_1_2_aarch64:2026.12.09-1@sha256:9f39d449253e828321c748953154385febda6a1b71e4d03fec13a58294371a39 AS base-musl-arm64

FROM base-${LIBC}-${TARGETARCH} AS build
ARG OPENSSL_VERSION=3.5.10
ARG OPENSSL_SHA256=809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03

RUN if command -v dnf >/dev/null; then dnf install -y perl-IPC-Cmd perl-Time-Piece && dnf clean all; \
    else apk add --no-cache perl linux-headers; fi

ADD --checksum=sha256:${OPENSSL_SHA256} https://github.com/openssl/openssl/releases/download/openssl-${OPENSSL_VERSION}/openssl-${OPENSSL_VERSION}.tar.gz /src/openssl.tar.gz
RUN mkdir -p /src/openssl \
 && tar -xzf /src/openssl.tar.gz -C /src/openssl --strip-components=1 \
 && cd /src/openssl \
 && ./Configure --prefix=/opt/openssl --libdir=lib --openssldir=/etc/ssl \
      no-shared no-tests no-docs no-apps no-legacy -fPIC \
 && make -j"$(nproc)" build_libs \
 && make install_dev

ARG LIBSSH2_VERSION=1.11.1
ARG LIBSSH2_SHA256=d9ec76cbe34db98eec3539fe2c899d26b0c837cb3eb466a56b0f109cabf658f7

ADD --checksum=sha256:${LIBSSH2_SHA256} https://github.com/libssh2/libssh2/releases/download/libssh2-${LIBSSH2_VERSION}/libssh2-${LIBSSH2_VERSION}.tar.gz /src/libssh2.tar.gz
RUN mkdir -p /src/libssh2 \
 && tar -xzf /src/libssh2.tar.gz -C /src/libssh2 --strip-components=1 \
 && cmake -S /src/libssh2 -B /build-libssh2 \
      -DCMAKE_BUILD_TYPE=Release \
      -DCMAKE_INSTALL_PREFIX=/opt/libssh2 \
      -DCMAKE_INSTALL_LIBDIR=lib \
      -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
      -DCMAKE_C_FLAGS=-DLIBSSH2_NO_RSA_SHA1 \
      -DBUILD_SHARED_LIBS=OFF \
      -DBUILD_STATIC_LIBS=ON \
      -DBUILD_EXAMPLES=OFF \
      -DBUILD_TESTING=OFF \
      -DCRYPTO_BACKEND=OpenSSL \
      -DOPENSSL_ROOT_DIR=/opt/openssl \
      -DOPENSSL_USE_STATIC_LIBS=TRUE \
      -DENABLE_ZLIB_COMPRESSION=OFF \
 && cmake --build /build-libssh2 -j"$(nproc)" \
 && cmake --install /build-libssh2

COPY src/build/libssh2-check /src/libssh2-check
RUN cmake -S /src/libssh2-check -B /build-libssh2-check \
      -DCMAKE_PREFIX_PATH=/opt/libssh2 \
      -DOPENSSL_ROOT_DIR=/opt/openssl \
      -DOPENSSL_USE_STATIC_LIBS=TRUE \
 && cmake --build /build-libssh2-check \
 && /build-libssh2-check/libssh2-check

COPY libgit2 /src/libgit2
RUN cmake -S /src/libgit2 -B /build \
      -DCMAKE_BUILD_TYPE=Release \
      -DBUILD_SHARED_LIBS=ON \
      -DBUILD_TESTS=OFF \
      -DBUILD_CLI=OFF \
      -DBUILD_EXAMPLES=OFF \
      -DUSE_SSH=libssh2 \
      -DLIBSSH2_INCLUDE_DIR=/opt/libssh2/include \
      -DLIBSSH2_LIBRARY="/opt/libssh2/lib/libssh2.a;/opt/openssl/lib/libssl.a;/opt/openssl/lib/libcrypto.a" \
      -DHAVE_LIBSSH2_MEMORY_CREDENTIALS=ON \
      -DUSE_HTTPS=OpenSSL \
      -DOPENSSL_ROOT_DIR=/opt/openssl \
      -DOPENSSL_USE_STATIC_LIBS=TRUE \
      -DLINK_WITH_STATIC_LIBRARIES=ON \
      -DUSE_SHA1=builtin \
      -DUSE_SHA256=HTTPS \
      -DUSE_COMPRESSION=builtin \
      -DUSE_REGEX=builtin \
      -DUSE_HTTP_PARSER=builtin \
      -DUSE_AUTH_NEGOTIATE=OFF \
      -DUSE_AUTH_NTLM=builtin \
      -DCMAKE_SHARED_LINKER_FLAGS="-Wl,--exclude-libs,ALL -Wl,--no-undefined" \
 && cmake --build /build -j"$(nproc)" \
 && mkdir -p /out \
 && cp "$(readlink -f /build/libgit2.so)" /out/libgit2.so \
 && strip --strip-unneeded /out/libgit2.so \
 && cp /src/libgit2/COPYING /out/COPYING \
 && cp /src/openssl/LICENSE.txt /out/OPENSSL-LICENSE.txt \
 && cp /src/libssh2/COPYING /out/LIBSSH2-COPYING

FROM scratch
COPY --from=build /out/ /
