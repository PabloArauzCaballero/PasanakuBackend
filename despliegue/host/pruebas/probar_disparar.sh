#!/usr/bin/env bash
# disparar-despliegue.sh REAL con un `docker` falso en el PATH que contesta como el tinker de Coolify (doble declarado).
# No toca Docker ni la red.
#
#   despliegue/host/pruebas/probar_disparar.sh
set -uo pipefail
GUION=$(cd "$(dirname "$0")/.." && pwd)/disparar-despliegue.sh
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
mkdir "$T/bin"
git -c init.defaultBranch=main init -q "$T/repo"
git -C "$T/repo" -c user.name=p -c user.email=p@ejemplo.invalid commit -q --allow-empty -m uno
SHA=$(git -C "$T/repo" rev-parse HEAD)
cat >"$T/bin/docker" <<'FALSO'
#!/usr/bin/env bash
echo "$*" >"$DOBLE/pedido"
[ ! -e "$DOBLE/sordo" ] || { trap '' TERM; exec sleep 30; }
[ ! -e "$DOBLE/colgado" ] || exec sleep 30
cat "$DOBLE/respuesta"
exit "$(cat "$DOBLE/rc" 2>/dev/null || echo 0)"
FALSO
command -v timeout >/dev/null || cat >"$T/bin/timeout" <<'FALSO'
#!/usr/bin/env bash
exec perl -e '$k=0; if($ARGV[0] eq "-k"){shift; $k=shift} $s=shift; $p=fork; if(!$p){exec @ARGV}
$SIG{ALRM}=sub{die "t\n"}; eval{alarm $s; waitpid $p,0; $rc=$?>>8; alarm 0}; exit $rc unless $@;
kill "TERM",$p; eval{alarm $k; waitpid $p,0; alarm 0}; exit 124 unless $@; kill "KILL",$p; waitpid $p,0; exit 137' -- "$@"
FALSO
chmod +x "$T"/bin/*
FALLOS=0
caso() { # descripcion salida_esperada texto respuesta
  local d=$1 rc=$2 texto=$3 salida obtenido
  printf '%b' "$4" >"$T/respuesta"
  salida=$(PATH="$T/bin:$PATH" DOBLE=$T APORTAYA_REPO=${REPO:-$T/repo} APORTAYA_TOPE_DOCKER=${TOPE:-60} bash "$GUION" 2>&1)
  obtenido=$?
  if [ "$obtenido" = "$rc" ] && grep -qF -- "$texto" <<<"$salida"; then
    echo "PASS $d"
  else
    echo "FAIL $d (salida $obtenido: $salida)"
    FALLOS=$((FALLOS + 1))
  fi
}
uno="ESPERADA aportaya-api\nencolado aportaya-api u1 en $SHA\n"
dos="${uno}ESPERADA aportaya-web\n"

echo "== correcto"
caso "las dos encoladas" 0 "encolado aportaya-web u2 en $SHA" "${dos}encolado aportaya-web u2 en $SHA\nFIN\n"
if grep -qF "commit: \"$SHA\", force_rebuild: false, is_api: true" "$T/pedido"; then
  echo "PASS pide el commit del clon, sin forzar la construccion"
else
  echo "FAIL el pedido a Coolify no es el esperado"
  FALLOS=$((FALLOS + 1))
fi
echo "== limite"
caso "una sola aplicacion" 0 "encolado aportaya-api u1" "${uno}FIN\n"
caso "ninguna aplicacion" 1 "no hay ninguna aplicacion" 'FIN\n'
caso "una se saltea" 1 "se encolaron 1 de 2" "${dos}NO aportaya-web: skipped\nFIN\n"
echo "== invalido"
caso "cola llena" 1 "NO aportaya-web: queue_full" "${dos}NO aportaya-web: queue_full\nFIN\n"
caso "respuesta cortada" 1 "llego incompleta" "$uno"
echo 1 >"$T/rc"
caso "tinker sale con error" 1 "llego incompleta (salida 1)" "${uno}FIN\n"
rm "$T/rc"
: >"$T/colgado"
TOPE=1 caso "Coolify no contesta" 1 "Coolify no contesto en 1 s" ''
rm "$T/colgado"
: >"$T/sordo"
TOPE=1 caso "Coolify ignora el TERM (137)" 1 "Coolify no contesto en 1 s" ''
rm "$T/sordo"
REPO=$T/no-existe caso "sin clon no se encola nada" 1 "no se pudo leer el commit" "${uno}FIN\n"

echo "fallos: $FALLOS"
[ "$FALLOS" = 0 ]
