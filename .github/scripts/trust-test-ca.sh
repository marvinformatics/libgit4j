#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 || ( "$1" != install && "$1" != remove ) ]]; then
  echo "usage: $0 install|remove <directory>" >&2
  echo "  install: creates a throwaway ECDSA P-256 test CA in <directory> and trusts it machine-wide" >&2
  echo "  remove:  removes that CA from the trust store again; for CI runners only" >&2
  exit 2
fi

action="$1"
directory="$2"
pem="${directory}/ca.pem"

if [[ "${action}" == install ]]; then
  mkdir -p "${directory}"
  common_name="libgit4j test CA ${GITHUB_RUN_ID:-local}-${GITHUB_RUN_ATTEMPT:-0}"
  keytool -genkeypair -alias ca -keyalg EC -groupname secp256r1 -dname "CN=${common_name}" -ext bc:c \
    -validity 2 -keystore "${directory}/ca.p12" -storetype PKCS12 -storepass test-only
  keytool -exportcert -alias ca -rfc -keystore "${directory}/ca.p12" -storetype PKCS12 -storepass test-only \
    -file "${pem}"
  echo "${common_name}" > "${directory}/ca.cn"
  case "$(uname -s)" in
    Darwin) sudo security add-trusted-cert -d -r trustRoot -k /Library/Keychains/System.keychain "${pem}" ;;
    MINGW* | MSYS*) certutil -addstore -f Root "$(cygpath -w "${pem}")" ;;
    *) echo "trusting a CA is only scripted for macOS and Windows runners" >&2; exit 1 ;;
  esac
  exit 0
fi

if [[ ! -f "${directory}/ca.cn" ]]; then
  echo "no test CA in ${directory}; nothing to remove"
  exit 0
fi
common_name="$(cat "${directory}/ca.cn")"
case "$(uname -s)" in
  Darwin)
    sudo security remove-trusted-cert -d "${pem}"
    sudo security delete-certificate -c "${common_name}" /Library/Keychains/System.keychain
    ;;
  MINGW* | MSYS*) certutil -delstore Root "${common_name}" ;;
esac
