# funciones comunes del banco REV-B8 (Kong 3.9.1 real; upstream = eco.py del host, doble declarado)
source "$(dirname "${BASH_SOURCE[0]}")/env.sh"
P=18004
CORS=https://web.ejemplo.test
# arrancar <desc> <imagen> <entorno|AUSENTE> <esperado: arranca|no> [args extra de docker run...] [-- cmd...]
arrancar() {
  local desc="$1" img="$2" ent="$3" esp="$4"; shift 4
  local env=(-e APORTAYA_CORS_ORIGENES=$CORS -e KONG_JWKS_ESPERA=0 --add-host host.docker.internal:host-gateway)
  [ "$ent" = AUSENTE ] || env+=(-e "APORTAYA_ENTORNO=$ent")
  docker rm -f revb8-k >/dev/null 2>&1
  local pre=() post=() seen=0
  for a in "$@"; do if [ "$a" = "--" ]; then seen=1; continue; fi; if [ $seen = 0 ]; then pre+=("$a"); else post+=("$a"); fi; done
  docker run -d --name revb8-k -p "127.0.0.1:$P:8000" "${env[@]}" "${pre[@]}" "$img" "${post[@]}" >/dev/null 2>"$SB/run.err" || { echo "FALLA-RUN $desc: $(tail -1 $SB/run.err)"; return; }
  local i st
  for i in $(seq 1 60); do
    st=$(docker inspect -f '{{.State.Status}}' revb8-k 2>/dev/null)
    [ "$st" = exited ] && break
    curl -s -o /dev/null --max-time 2 "http://127.0.0.1:$P/api/v1/version" && break
    sleep 1
  done
  local v s z
  v=$(curl -s -o /dev/null --max-time 3 -w '%{http_code}' "http://127.0.0.1:$P/api/v1/version")
  s=$(curl -s -o "$SB/sim.body" --max-time 3 -w '%{http_code}' -X POST "http://127.0.0.1:$P/api/v1/qr/simulador/pagos/U")
  z=$(curl -s -o "$SB/zz.body" --max-time 3 -w '%{http_code}' -X POST "http://127.0.0.1:$P/api/v1/zzulador/pagos/U")
  st=$(docker inspect -f '{{.State.Status}}' revb8-k); local ex; ex=$(docker inspect -f '{{.State.ExitCode}}' revb8-k)
  local llego=""; grep -qs '"ECO"' "$SB/sim.body" "$SB/zz.body" && llego=" LLEGA-AL-UPSTREAM:$(cat "$SB/sim.body" "$SB/zz.body" | grep -o '"path": "[^"]*"' | tr '\n' ' ')"
  local guard=""; docker logs revb8-k 2>&1 | grep -q 'NO SE ARRANCA' && guard=" [guardia: NO SE ARRANCA]"
  local real="arranca"; [ "$st" = exited ] && real="no"
  local ver="OK"; [ "$real" = "$esp" ] || ver="DISTINTO"
  [ -n "$llego" ] && [ "$esp" = no ] && ver="DISTINTO"
  printf '%-8s %-60s ent=%-12s esperado=%-7s real=%-7s estado=%s exit=%s /version=%s POST /qr/simulador=%s POST /zzulador=%s%s%s\n' \
    "$ver" "$desc" "'$ent'" "$esp" "$real" "$st" "$ex" "$v" "$s" "$z" "$guard" "$llego"
  docker rm -f revb8-k >/dev/null 2>&1
}
