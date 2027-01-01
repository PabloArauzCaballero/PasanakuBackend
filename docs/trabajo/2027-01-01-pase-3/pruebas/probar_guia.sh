#!/usr/bin/env bash
# Pruebas de lo nuevo de la guia del tercer pase, con docker, git, systemctl y flock SIMULADOS. No toca nada fuera de un temporal.
#   docs/trabajo/2027-01-01-pase-3/pruebas/probar_guia.sh
# shellcheck disable=SC2016,SC2034  # las condiciones van entre comillas simples a proposito: las evalua «es»
set -uo pipefail
RAIZ=$(cd "$(dirname "$0")/../../../.." && pwd)
D1=$RAIZ/docs/trabajo/2026-12-25-d1-pases
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
python3 -B "$D1/guiones/extraer.py" "$D1/GUIA-DEL-PASE.md" "$T/bloques" >/dev/null || exit 1
mkdir "$T/bin"
V=a2d579fdc6e2585cb0e08f421d2a30d436cdfb26
cat >"$T/bin/systemctl" <<'D'
#!/usr/bin/env bash
case $1 in is-active) case $2 in *autodespliegue*) cat "$M/auto" ;; *) echo active ;; esac ;; esac
D
printf '#!/bin/sh\nexit 0\n' >"$T/bin/flock"
cat >"$T/bin/git" <<'D'
#!/usr/bin/env bash
case "$3" in diff) [ -e "$M/mismo-contenido" ] ;; show) cat "$M/del-repo" ;; ls-remote) : ;; esac
D
cat >"$T/bin/docker" <<'D'
#!/usr/bin/env bash
echo "$*" >>"$M/llamadas"
case $1 in
  ps) [ -e "$M/sin-prometheus" ] || echo prometheus-abc ;;
  inspect) cat "$M/montado" ;;
  restart) echo "$2" >>"$M/reinicios" ;;
  exec) case "$*" in
      *promtool*) cat >/dev/null; [ ! -e "$M/invalido" ] ;;
      *ready*) [ ! -e "$M/no-queda-listo" ] ;;
    esac ;;
esac
D
chmod +x "$T"/bin/*
MAL=0; N=0
es() { if eval "$2"; then echo "  bien  $1"; else echo "  MAL   $1"; sed 's/^/        /' "$M/salida"; MAL=$((MAL + 1)); fi; }
correr() { (export PATH="$T/bin:$PATH" M PASE=$V PASE_PAUSA=0; cd "$M/raiz" && bash -c '. "$0"; '"$1" "$T/f.sh") >"$M/salida" 2>&1; }

echo "Cerrar el segundo pase"
mundo() {
  M=$T/m$((N += 1)); mkdir -p "$M/raiz/pase/estado" "$M/raiz/respaldos" "$M/raiz/vigia"; export M
  sed "s|cd /opt/aportaya|cd $M/raiz|" "$T/bloques/funciones.sh" >"$T/f.sh"
  echo inactive >"$M/auto"; echo "$V" >"$M/raiz/ultimo-construido"; touch "$M/raiz/vigia/mantenimiento"
  for e in preparar canales cerrar desplegar comprobar confirmar abrir; do echo "SEGUIR $V 1 31/12" >"$M/raiz/pase/estado/$e"; done
  date >"$M/raiz/pase/estado/base-tocada"
}
movio() { [ ! -e "$M/raiz/pase/estado/base-tocada" ] && [ -e "$M/raiz/respaldos/estado-pase-2/base-tocada" ]; }
quieto() { [ -e "$M/raiz/pase/estado/base-tocada" ] && [ -e "$M/raiz/pase/estado/preparar" ]; }
mundo; correr cerrar_pase_anterior; es "correcto: mueve las marcas" 'grep -qx SEGUIR "$M/salida" && movio'
correr cerrar_pase_anterior; es "limite: repetirlo dice SEGUIR" 'grep -q "ya se habia cerrado" "$M/salida"'
mundo; echo 5d3446ed0a242ad673eec9d4d2fc65f8d61e7a25 >"$M/raiz/ultimo-construido"; touch "$M/mismo-contenido"; correr cerrar_pase_anterior
es "limite: desplegado el commit de test con el mismo contenido" 'grep -qx SEGUIR "$M/salida" && movio'
mundo; rm "$M/raiz/pase/estado/abrir"; correr cerrar_pase_anterior; es "invalido: sin «abrir» no se mueve nada" 'grep -q "^PARAR.*abrir" "$M/salida" && quieto'
mundo; echo "PARAR $V 1" >"$M/raiz/pase/estado/abrir"; correr cerrar_pase_anterior; es "invalido: «abrir» en PARAR" 'grep -q "^PARAR" "$M/salida" && quieto'
mundo; echo active >"$M/auto"; correr cerrar_pase_anterior; es "invalido: despliegue automatico prendido" 'grep -q "^PARAR.*automatico" "$M/salida" && quieto'
mundo; echo 1111111111 >"$M/raiz/ultimo-construido"; correr cerrar_pase_anterior; es "invalido: desplegado otro codigo" 'grep -q "^PARAR.*desplegado" "$M/salida" && quieto'
mundo; echo x >"$M/raiz/respaldos/pase-en-curso.txt"; correr cerrar_pase_anterior; es "invalido: hay un pase en curso" 'grep -q "^PARAR.*en curso" "$M/salida" && quieto'
mundo; echo "SEGUIR ffffffffff 1" >"$M/raiz/pase/estado/preparar"; correr cerrar_pase_anterior; es "invalido: el tercer pase ya empezo" 'grep -q "^PARAR.*tercer" "$M/salida" && quieto'

echo "Copiar prometheus.yml"
mundo_p() {
  M=$T/m$((N += 1)); mkdir -p "$M/raiz/respaldos" "$M/raiz/app"; export M; sed "s|XXXX|XXXX|" "$T/bloques/funciones.sh" >"$T/f.sh"
  echo viejo >"$M/raiz/app/prometheus.yml"; echo "$M/raiz/app/prometheus.yml" >"$M/montado"; echo nuevo >"$M/del-repo"; : >"$M/llamadas"
}
hay() { cat "$M/raiz/app/prometheus.yml"; }
guardados() { ls "$M"/raiz/respaldos/prometheus-*.yml 2>/dev/null | wc -l | tr -d ' '; }
mundo_p; correr copiar_prometheus; es "correcto: guarda, copia y reinicia" 'grep -q "SEGUIR$" "$M/salida" && [ "$(hay) $(guardados)" = "nuevo 1" ] && grep -q prometheus-abc "$M/reinicios"'
mundo_p; echo viejo >"$M/del-repo"; correr copiar_prometheus; es "limite: igual al del repo, no toca" 'grep -q "SEGUIR$" "$M/salida" && [ "$(guardados)" = 0 ] && [ ! -e "$M/reinicios" ]'
mundo_p; touch "$M/invalido"; correr copiar_prometheus; es "invalido: el del repo no pasa promtool" 'grep -q "^PARAR" "$M/salida" && [ "$(hay)" = viejo ] && [ ! -e "$M/reinicios" ]'
mundo_p; touch "$M/no-queda-listo"; correr copiar_prometheus; es "invalido: no queda listo, repone el de antes" 'grep -q "^PARAR.*repuso" "$M/salida" && [ "$(hay)" = viejo ]'
mundo_p; : >"$M/del-repo"; correr copiar_prometheus; es "invalido: el del repo vacio" 'grep -q "^PARAR" "$M/salida" && [ "$(hay)" = viejo ]'
mundo_p; echo "$M/raiz/app" >"$M/montado"; correr copiar_prometheus; es "invalido: lo montado es una carpeta" 'grep -q "^PARAR.*no es un archivo" "$M/salida"'
mundo_p; touch "$M/sin-prometheus"; correr copiar_prometheus; es "invalido: no hay prometheus" 'grep -q "^PARAR" "$M/salida" && [ "$(hay)" = viejo ]'

echo "De que version parte (juez)"
juez() { # desplegado · tres banderas
  M=$T/m$((N += 1)); mkdir -p "$M/raiz/repo"; export M
  printf '%s\nlisto\nbase con #1001: %s, base con el tramo 1: %s, base con este pase: %s\n' "$1" "$2" "$3" "$4" >"$M/v"
  cp "$D1/guiones/juicios.sh" "$T/f.sh"; correr 'j_version "$M/v"'
}
juez a2d579fdc true true false; es "correcto: a2d579fdc con la base de antes" 'grep -qx SEGUIR "$M/salida"'
juez 5d3446ed0 true true false; es "invalido: otro contenido" 'grep -q "^PARAR.*espera a2d579fdc" "$M/salida"'
juez a2d579fdc true true true; es "invalido: la base ya tiene el tercer pase" 'grep -q "^PARAR" "$M/salida"'
juez eec213297 true true false; es "invalido: el punto de partida viejo ya no vale" 'grep -q "^PARAR" "$M/salida"'

echo "instalar.sh: no cambiar de codigo con un pase a medias"
guardia() { # codigo_instalado base_tocada estado_de_abrir
  M=$T/m$((N += 1)); mkdir -p "$M/raiz/pase/estado"; export M
  [ -z "$1" ] || echo "$1" >"$M/raiz/pase/PASE"
  [ "$2" = no ] || date >"$M/raiz/pase/estado/base-tocada"
  [ -z "$3" ] || echo "$3 1 31/12" >"$M/raiz/pase/estado/abrir"
  { echo 'PASE=ffffffffffffffffffffffffffffffffffffffff'; sed -n '/^# Con un pase que ya cambio/,/fi$/p' "$D1/guiones/instalar.sh"; echo 'echo SIGUE'; } >"$T/f.sh"
  correr :
}
guardia $V si "SEGUIR $V"; es "correcto: el pase anterior termino" 'grep -qx SIGUE "$M/salida"'
guardia "" no ""; es "limite: primera instalacion" 'grep -qx SIGUE "$M/salida"'
guardia $V no ""; es "limite: preparado pero sin tocar la base" 'grep -qx SIGUE "$M/salida"'
guardia ffffffffffffffffffffffffffffffffffffffff si ""; es "limite: reinstalar el mismo pase a medias" 'grep -qx SIGUE "$M/salida"'
guardia $V si ""; es "invalido: base tocada y sin «abrir»" 'grep -q "^PARAR.*no esta terminado" "$M/salida" && ! grep -q SIGUE "$M/salida"'
guardia $V si "SEGUIR 1111111111111111111111111111111111111111"; es "invalido: «abrir» es de otro codigo" 'grep -q "^PARAR" "$M/salida"'

echo "Paso 4-B: la base ya protegida contra lo anotado"
base() { # volumen_hoy personas_hoy cerrado_hoy codigo_anotado cerrado_anotado
  M=$T/m$((N += 1)); mkdir -p "$M/raiz/respaldos"; export M
  printf 'vol /v\n36\n25|100.00\n' >"$M/raiz/respaldos/pg-antes.txt"; [ -z "$4" ] || echo "$4 $5" >"$M/raiz/respaldos/pg-antes.clave"
  { sed -n '/^cerrado_desde() {/,/^proteger_pg() {/p' "$T/bloques/funciones.sh" | sed '$d'
    printf 'ver_pg() { printf "%%s\\n" "%s" %s "25|100.00"; }\ncerrado_desde() { echo %s; }\n' "$1" "$2" "$3"; } >"$T/f.sh"
  correr 'como_antes && echo SIGUE'
}
base "vol /v" 36 h1 $V h1; es "correcto: igual que antes" 'grep -qx SIGUE "$M/salida"'
base "otro /o" 36 h1 $V h1; es "invalido: otro volumen, mismos datos" 'grep -q "^PARAR.*volumen" "$M/salida"'
base "vol /v" 35 h1 $V h1; es "invalido: faltan datos con TEST cerrado" 'grep -q "^PARAR.*menos datos" "$M/salida"'
base "vol /v" 37 h1 $V h1; es "limite: hay mas datos con TEST cerrado" 'grep -qx SIGUE "$M/salida"'
base "vol /v" 35 h2 $V h1; es "limite: TEST se abrio desde entonces" 'grep -qx SIGUE "$M/salida"'
base "vol /v" 1 h1 "" ""; es "limite: archivo de un pase anterior, sin codigo" 'grep -qx SIGUE "$M/salida"'
base "vol /v" 1 h1 ffff h1; es "limite: archivo de otro pase, con codigo" 'grep -qx SIGUE "$M/salida"'
base "otro /o" 36 h1 "" ""; es "invalido: archivo de un pase anterior y otro volumen" 'grep -q "^PARAR.*volumen" "$M/salida"'

echo "Veredicto de un corte de «cerrar»"
veredicto() { # init · hay_aviso
  M=$T/m$((N += 1)); mkdir -p "$M/raiz/respaldos/pase"; export M
  [ "$2" = no ] && echo 'MISMA BASE: SEGUIR' >"$M/raiz/respaldos/pase/cerrar-100.txt" || echo 'AVISAR: no se pudo proteger; SEGUIR' >"$M/raiz/respaldos/pase/cerrar-100.txt"
  { echo "docker() { echo '$1'; }; E=cerrar; F=respaldos/pase; m=bien; fin=SEGUIR"; sed -n '/^# despues de un «cerrar» repetido/,/^fi$/p' "$D1/ensayo/servidor-simulado/cortar.sh"; echo 'echo "$m"'; } >"$T/f.sh"
  correr :
}
veredicto true no; es "correcto: protegida" 'grep -qx bien "$M/salida"'
veredicto "<nil>" no; es "invalido: sin init" 'grep -qx MAL "$M/salida"'
veredicto true si; es "invalido: aviso de no proteger" 'grep -qx MAL "$M/salida"'

if [ $MAL = 0 ]; then echo "TODO BIEN"; else echo "FALLAS: $MAL"; exit 1; fi
