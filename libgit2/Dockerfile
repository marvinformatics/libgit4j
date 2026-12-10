FROM quay.io/pypa/manylinux_2_28_x86_64:2026.12.09-1@sha256:0f9ea13290d1f6b5c77cffbade29e127b0b1905a240afa4d79a18f5276c1a08d AS base-amd64
FROM quay.io/pypa/manylinux_2_28_aarch64:2026.12.09-1@sha256:dfe4867a17a887bb249f5a293a001e063c4a2a28b063b1a3a6d72f479cada460 AS base-arm64

FROM base-${TARGETARCH} AS build
ARG OPENSSL_VERSION=3.5.10
ARG OPENSSL_SHA256=809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03

RUN dnf install -y perl-IPC-Cmd-1.02-1.el8 perl-Time-Piece-1.31-423.el8_10.1 && dnf clean all

ADD --checksum=sha256:${OPENSSL_SHA256} https://github.com/openssl/openssl/releases/download/openssl-${OPENSSL_VERSION}/openssl-${OPENSSL_VERSION}.tar.gz /src/openssl.tar.gz
RUN mkdir -p /src/openssl \
 && tar -xzf /src/openssl.tar.gz -C /src/openssl --strip-components=1 \
 && cd /src/openssl \
 && ./Configure --prefix=/opt/openssl --libdir=lib --openssldir=/etc/ssl \
      no-shared no-tests no-docs no-apps no-legacy -fPIC \
 && make -j"$(nproc)" build_libs \
 && make install_dev

COPY libgit2 /src/libgit2
RUN cmake -S /src/libgit2 -B /build \
      -DCMAKE_BUILD_TYPE=Release \
      -DBUILD_SHARED_LIBS=ON \
      -DBUILD_TESTS=OFF \
      -DBUILD_CLI=OFF \
      -DBUILD_EXAMPLES=OFF \
      -DUSE_SSH=OFF \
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
      -DCMAKE_SHARED_LINKER_FLAGS="-Wl,--exclude-libs,ALL" \
 && cmake --build /build -j"$(nproc)" \
 && mkdir -p /out \
 && cp "$(readlink -f /build/libgit2.so)" /out/libgit2.so \
 && strip --strip-unneeded /out/libgit2.so \
 && cp /src/libgit2/COPYING /out/COPYING \
 && cp /src/openssl/LICENSE.txt /out/OPENSSL-LICENSE.txt

FROM scratch
COPY --from=build /out/ /
