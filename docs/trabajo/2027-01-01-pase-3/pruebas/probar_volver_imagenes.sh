#!/usr/bin/env bash
# Prueba, con Docker de verdad, los dos bloques a mano de HOJA-CORTA.md: «Antes de volver» y la marca de «Antes de abrir».
# Usa imagenes vacias aportaya/* y /opt/aportaya: SOLO en una maquina descartable (se niega si /opt/aportaya ya existe).
set -uo pipefail
RAIZ=$(cd "$(dirname "$0")/../../../.." && pwd); HOJA=$RAIZ/docs/trabajo/2026-12-25-d1-pases/HOJA-CORTA.md
CODIGO=${1:-1917a0e26de4612e144d4c5dd93e9ac0a9e7481d}
[ ! -e /opt/aportaya ] || { echo "PARAR: /opt/aportaya existe"; exit 1; }
sudo mkdir -p /opt/aportaya/bin /opt/aportaya/respaldos /opt/aportaya/logs && sudo chown -R "$(id -u)" /opt/aportaya
git -C "$RAIZ" show "$CODIGO:despliegue/host/imagenes.sh" > /opt/aportaya/bin/imagenes.sh
T=$(mktemp -d)
awk '/^cd \/opt\/aportaya && bash <<.FIN.$/ {p=1} p {print} /^FIN$/ {p=0}' "$HOJA" > "$T/volver.sh"
awk '/^cd \/opt\/aportaya && bash <<.FIN2.$/ {p=1} p {print} /^FIN2$/ {p=0}' "$HOJA" > "$T/abandonar.sh"
[ -s "$T/abandonar.sh" ] || { echo "MAL  no esta el bloque de antes de abandonar"; exit 1; }
grep -m1 'marca-a-mano' "$HOJA" > "$T/marca.sh"
[ -s "$T/volver.sh" ] && [ -s "$T/marca.sh" ] || { echo "MAL  no se pudieron sacar los bloques de la hoja"; exit 1; }
MAL=0
V=a2d579fdc6e2585cb0e08f421d2a30d436cdfb26
imagen() { printf 'FROM scratch\nLABEL v=%s\n' "$2" | docker build -q -t "$1" - > /dev/null; }
id() { docker image inspect -f '{{.Id}}' "$1" 2> /dev/null; }
mundo() {
  docker image ls --format '{{.Repository}}:{{.Tag}}' | grep '^aportaya/' | xargs -r docker rmi -f > /dev/null
  for s in identidad grupos kong web esquema; do
    imagen "aportaya/$s:sha-${V:0:12}" "vieja-$s"; imagen "aportaya/$s:test" "nueva-$s"
  done
  echo "/opt/aportaya/respaldos/antes-del-pase-x.dump $V" > /opt/aportaya/respaldos/pase-en-curso.txt
}
foto() { docker image ls --no-trunc --format '{{.Repository}}:{{.Tag}} {{.ID}}' | grep '^aportaya/' | sort; }
es() { if eval "$2"; then echo "bien $1"; else echo "MAL  $1"; sed 's/^/        /' "$T/salida"; MAL=$((MAL + 1)); fi; }
correr() { (cd /tmp && bash "$T/volver.sh") > "$T/salida" 2>&1; }
ultima() { tail -1 "$T/salida"; }
todas_viejas() { for s in identidad grupos kong web; do [ "$(id aportaya/$s:test)" = "$(id aportaya/$s:sha-${V:0:12})" ] || return 1; done; }

mundo; E=$(id aportaya/esquema:test)
es "antes: test tiene las nuevas" '! todas_viejas'
correr; es "normal: SEGUIR y test vuelve a las de antes" '[ "$(ultima)" = SEGUIR ] && todas_viejas'
es "esquema no se toca" '[ "$(id aportaya/esquema:test)" = "$E" ]'
F=$(foto); correr; es "dos veces: SEGUIR y nada cambia" '[ "$(ultima)" = SEGUIR ] && [ "$(foto)" = "$F" ]'
mundo; docker rmi "aportaya/grupos:sha-${V:0:12}" > /dev/null; F=$(foto); correr
es "falta una imagen guardada: PARAR, la nombra y no toca ninguna" 'ultima | grep -q "^PARAR: sin imagen guardada.*aportaya/grupos" && [ "$(foto)" = "$F" ]'
mundo; F=$(foto)
for caso in "una sola columna:/opt/aportaya/respaldos/antes-del-pase-x.dump" "commit corto:x.dump a2d579fdc" "vacio:" "separado por barra:x.dump|$V"; do
  echo "${caso#*:}" > /opt/aportaya/respaldos/pase-en-curso.txt; correr
  es "pase-en-curso.txt ${caso%%:*}: PARAR y no toca nada" 'ultima | grep -q "^PARAR: respaldos/pase-en-curso.txt" && [ "$(foto)" = "$F" ]'
done
echo "x.dump $V sobra" > /opt/aportaya/respaldos/pase-en-curso.txt; correr; es "una columna de mas: toma el commit igual" '[ "$(ultima)" = SEGUIR ] && todas_viejas'
mundo; rm /opt/aportaya/respaldos/pase-en-curso.txt; F=$(foto); correr
es "sin pase-en-curso.txt: PARAR y no toca nada" 'ultima | grep -q "^PARAR" && [ "$(foto)" = "$F" ]'
mundo; F=$(foto); (cd /tmp && DOCKER_HOST=unix:///no-existe bash "$T/volver.sh") > "$T/salida" 2>&1
es "Docker no contesta: PARAR" 'ultima | grep -q "^PARAR" && [ "$(foto)" = "$F" ]'

echo "-- antes de «abandonar»"
abandonar() { (cd /tmp && bash "$T/abandonar.sh") > "$T/salida" 2>&1; }
otro() { mundo; rm /opt/aportaya/respaldos/pase-en-curso.txt; rm -rf /opt/aportaya/pase; echo "$V" > /opt/aportaya/ultimo-construido; }
otro; E=$(id aportaya/esquema:test); abandonar
es "normal, sin pase en curso: SEGUIR y test vuelve a las de antes" '[ "$(ultima)" = SEGUIR ] && todas_viejas && [ "$(id aportaya/esquema:test)" = "$E" ]'
F=$(foto); abandonar; es "dos veces: SEGUIR y nada cambia" '[ "$(ultima)" = SEGUIR ] && [ "$(foto)" = "$F" ]'
otro; docker rmi "aportaya/kong:sha-${V:0:12}" > /dev/null; F=$(foto); abandonar
es "falta una imagen guardada: PARAR y no toca ninguna" 'ultima | grep -q "^PARAR: sin imagen guardada.*aportaya/kong" && [ "$(foto)" = "$F" ]'
otro; F=$(foto)
for caso in "vacio:" "commit corto:a2d579fdc"; do
  echo "${caso#*:}" > /opt/aportaya/ultimo-construido; abandonar
  es "ultimo-construido ${caso%%:*}: PARAR y no toca nada" 'ultima | grep -q "^PARAR: ultimo-construido" && [ "$(foto)" = "$F" ]'
done
rm /opt/aportaya/ultimo-construido; abandonar; es "sin ultimo-construido: PARAR y no toca nada" 'ultima | grep -q "^PARAR: ultimo-construido" && [ "$(foto)" = "$F" ]'
otro; mkdir -p /opt/aportaya/pase/estado; touch /opt/aportaya/pase/estado/base-tocada; F=$(foto); abandonar
es "con la base ya cambiada: PARAR y no toca nada" 'ultima | grep -q "^PARAR: la base ya cambio" && [ "$(foto)" = "$F" ]'
otro; F=$(foto); (cd /tmp && DOCKER_HOST=unix:///no-existe bash "$T/abandonar.sh") > "$T/salida" 2>&1
es "Docker no contesta: PARAR" 'ultima | grep -q "^PARAR" && [ "$(foto)" = "$F" ]'
rm -rf /opt/aportaya/pase

echo "-- la marca de «agotado», contra reconstruir-si-cambio.sh de verdad"
git init -q --bare "$T/gh.git"; git init -q "$T/c"; git -C "$T/c" -c user.name=s -c user.email=s@example.com commit -q --allow-empty -m uno; git -C "$T/c" push -q "$T/gh.git" HEAD:refs/heads/test
git clone -q "$T/gh.git" /opt/aportaya/repo -b test; S=$(git -C "$T/c" rev-parse HEAD)
git -C "$RAIZ" show "$CODIGO:despliegue/host/reconstruir-si-cambio.sh" > "$T/reconstruir.sh"
reconstruir() { : > /opt/aportaya/logs/autodespliegue.log; APORTAYA_RAIZ=/opt/aportaya APORTAYA_REPO_URL=$T/gh.git timeout 60 bash "$T/reconstruir.sh" > "$T/salida" 2>&1; cat /opt/aportaya/logs/autodespliegue.log >> "$T/salida"; }
marcar() { (cd /opt/aportaya && bash "$T/marca.sh"); }
echo "$V" > /opt/aportaya/ultimo-construido
reconstruir; es "sin la marca, intentaria desplegar" 'grep -q "test avanzo" "$T/salida"'
rm -f /opt/aportaya/ultimo-fallido /opt/aportaya/ultimo-fallido.reintento; echo "$V" > /opt/aportaya/ultimo-construido
marcar; reconstruir; es "con la marca, no intenta nada" '! grep -qE "test avanzo|reintento" "$T/salida" && [ "$(cat /opt/aportaya/ultimo-construido)" = "$V" ]'
rm -f /opt/aportaya/ultimo-fallido*; echo "$S" > /opt/aportaya/ultimo-construido; marcar
es "si son iguales, la orden no marca nada" '[ ! -e /opt/aportaya/ultimo-fallido ]'
echo "FIN: MAL $MAL"; [ "$MAL" = 0 ]
