#!/usr/bin/env bash

registry_curl() {
  curl --retry 8 --retry-max-time 300 "$@"
}
