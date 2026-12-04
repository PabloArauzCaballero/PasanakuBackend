#!/usr/bin/env bash
# JWT RS256 SINTETICO (REV-B5). token.sh <pem> <kid> <ttl> [iat_offset]
set -euo pipefail
b64url() { openssl base64 -e -A | tr '+/' '-_' | tr -d '='; }
a=$(( $(date +%s) + ${4:-0} ))
h=$(printf '{"alg":"RS256","typ":"JWT","kid":"%s"}' "$2" | b64url)
p=$(printf '{"sub":"00000000-0000-4000-8000-0000000000c5","kid":"%s","iss":"aportaya-identidad","rol":"PARTICIPANTE","iat":%d,"exp":%d}' "$2" "$a" "$((a + $3))" | b64url)
s=$(printf '%s.%s' "$h" "$p" | openssl dgst -sha256 -sign "$1" | b64url)
printf '%s.%s.%s' "$h" "$p" "$s"
