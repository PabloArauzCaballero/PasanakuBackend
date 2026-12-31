#!/usr/bin/env bash
# Encola en Coolify el despliegue de cada aplicacion `aportaya%` con el commit del clon del host. Solo ENCOLA: quien
# espera el resultado es reconstruir-si-cambio.sh. Sale 0 solo si TODAS las aplicaciones quedaron encoladas.
#
# Se instala a mano: install -m 700 despliegue/host/disparar-despliegue.sh /opt/aportaya/bin/
set -uo pipefail
REPO=${APORTAYA_REPO:-/opt/aportaya/repo}
SHA=$(git -C "$REPO" rev-parse HEAD 2>/dev/null)
[[ $SHA =~ ^[0-9a-f]{40}$ ]] || { echo "FALLA no se pudo leer el commit de $REPO"; exit 1; }

# shellcheck disable=SC2016  # es PHP: los `$` no son de bash
PHP='foreach(\App\Models\Application::where("name","like","aportaya%")->orderBy("id")->get() as $a){
  echo "ESPERADA ".$a->name."\n";
  try{
    $u=(string) new \Visus\Cuid2\Cuid2();
    $r=queue_application_deployment(application: $a, deployment_uuid: $u, commit: "__SHA__", force_rebuild: false, is_api: true);
    $s=$r["status"]??"sin respuesta";
    echo $s==="queued" ? "encolado ".$a->name." ".$u." en __SHA__\n" : "NO ".$a->name.": ".$s." ".($r["message"]??"")."\n";
  }catch(\Throwable $e){ echo "NO ".$a->name.": ".get_class($e)."\n"; }
}
echo "FIN\n";'

SALIDA=$(timeout -k 10 "${APORTAYA_TOPE_DOCKER:-60}" docker exec coolify php artisan tinker --execute="${PHP//__SHA__/$SHA}" 2>&1)
RC=$?
grep -E '^(encolado|NO) ' <<<"$SALIDA"
ESPERADAS=$(grep -c '^ESPERADA ' <<<"$SALIDA")
ENCOLADAS=$(grep -cE "^encolado .+ en $SHA\$" <<<"$SALIDA")
if [ "$RC" = 124 ] || [ "$RC" = 137 ]; then
  echo "FALLA Coolify no contesto en ${APORTAYA_TOPE_DOCKER:-60} s: revisar la cola antes de repetir"
elif [ "$RC" != 0 ] || ! grep -qx FIN <<<"$SALIDA"; then
  echo "FALLA la respuesta de Coolify llego incompleta (salida $RC)"
elif [ "$ESPERADAS" = 0 ]; then
  echo "FALLA no hay ninguna aplicacion aportaya% en Coolify"
elif [ "$ENCOLADAS" != "$ESPERADAS" ]; then
  echo "FALLA se encolaron $ENCOLADAS de $ESPERADAS aplicaciones"
else
  exit 0
fi
exit 1
