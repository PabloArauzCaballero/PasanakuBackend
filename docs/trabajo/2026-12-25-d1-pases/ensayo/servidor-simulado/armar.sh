#!/usr/bin/env bash
# Monta en esta maquina un servidor simulado en /opt/aportaya, con PostgreSQL de verdad. Uso: armar.sh <version vieja> <version del pase> <commit de la guia>
# Necesita docker y python3. NUNCA en el servidor de TEST: se niega si /opt/aportaya ya existe y no es suyo.
set -euo pipefail
YO=$(cd "$(dirname "$0")" && pwd); REPO=$(git -C "$YO" rev-parse --show-toplevel); ANTES=$(git -C "$REPO" rev-parse "$1^{commit}"); PASE=$(git -C "$REPO" rev-parse "$2^{commit}"); GUIA=$(git -C "$REPO" rev-parse "$3^{commit}")
R=${SIM_RAIZ:-/dev/shm/aportaya-simulado}
[ ! -e "$R" ] && [ ! -e /opt/aportaya ] || { echo "PARAR: ya existe /opt/aportaya o $R"; exit 1; }
mkdir -p "$R"/{respaldos,logs,secretos,vigia,bin,pg,sim,fake,src/antes,src/despues}; ln -s "$R" /opt/aportaya; cd "$R"
echo "$R" > sim/es-simulado
for v in "antes:$ANTES" "despues:$PASE"; do git -C "$REPO" archive "${v#*:}" sql despliegue | tar -x -C "src/${v%%:*}"; done; chmod -R a+rX src
cat > pg/docker-compose.yml <<Y
services:
  # la base
  postgres:
    image: postgres:16
    container_name: aportaya-postgres
    command: ["-c","fsync=off","-c","max_connections=300"] # las de TEST (despliegue/host/infra-compose.yml): de ellas salen los candados
    environment: {POSTGRES_USER: pasanaku, POSTGRES_PASSWORD: ensayo, POSTGRES_DB: pasanaku, POSTGRES_INITDB_ARGS: "--encoding=UTF8 --locale=C"}
    volumes:
      - datos:/var/lib/postgresql/data
      - $R/src:/t:ro
volumes:
  datos: {}
Y
# Como TEST: las tres tablas por mes tienen 2026 y 2027 cortados a la medianoche de La Paz (se crearon con el codigo viejo y el
# anio de entonces). Un codigo sin #1295 no aplica sobre esta base desde el 1/1/2027.
for f in 03_aportes_pagos_qr/webhook_pasarela 09_auditoria_reportes/bitacora_evento 09_auditoria_reportes/registro_acceso_datos; do
  sed -i "s/date_trunc('year', current_date)/date_trunc('year', DATE '2026-06-01')/; s/AT TIME ZONE 'UTC'/AT TIME ZONE 'America\/La_Paz'/g" "src/antes/sql/10_tablas/$f.sql"
done
docker compose -p pgserv -f pg/docker-compose.yml up -d > /dev/null 2>&1; P=aportaya-postgres
until docker exec $P psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' > /dev/null 2>&1; do sleep 1; done
M=aportaya-minio; docker run -d --name $M -e MINIO_ROOT_USER=raiz-de-ensayo -e MINIO_ROOT_PASSWORD=clave-de-ensayo-1234 --entrypoint minio "${SIM_MINIO:-d1-minio:local}" server /tmp/datos > /dev/null # sin el arranque de la imagen, que sin red no termina
until docker exec $M sh -c 'mc alias set l http://127.0.0.1:9000 raiz-de-ensayo clave-de-ensayo-1234 > /dev/null 2>&1 && mc mb -p l/aportaya-archivos > /dev/null'; do sleep 1; done
docker exec $P bash -c 'ln -sfn /t/antes/sql /sql && PGUSER=pasanaku PGPASSWORD=ensayo PGHOST=127.0.0.1 PGDATABASE=pasanaku ROLES_CLAVE=ensayo bash /t/antes/despliegue/aplicar-esquema.sh' > logs/esquema.log 2>&1
# solo se toco el primer arranque: lo que se aplique despues con la version vieja es el codigo tal cual
for f in 03_aportes_pagos_qr/webhook_pasarela 09_auditoria_reportes/bitacora_evento 09_auditoria_reportes/registro_acceso_datos; do git -C "$REPO" show "$ANTES:sql/10_tablas/$f.sql" > "src/antes/sql/10_tablas/$f.sql"; done
[ "$(docker exec $P psql -U pasanaku -d pasanaku -tAc "select pg_get_expr(relpartbound, oid) from pg_class where oid = to_regclass('comun.bitacora_evento_202712')" | grep -c '2028-01-01 04:00')" = 1 ] || { echo "MAL  la base no quedo con los meses cortados como TEST"; exit 1; }
docker exec $P psql -U pasanaku -qc "ALTER DATABASE pasanaku SET app.entorno='dev'"
docker exec -e PGPASSWORD=ensayo $P sh -c 'cd /t/antes/sql && psql -U pasanaku -v ON_ERROR_STOP=1 -q -d pasanaku -f 61_dev/sembrar_dev.sql' > logs/semillas.log 2>&1
# La vuelta atras de verdad: el codigo de antes con los tres archivos de particiones del pase.
ARREGLO="sql/10_tablas/03_aportes_pagos_qr/webhook_pasarela.sql sql/10_tablas/09_auditoria_reportes/bitacora_evento.sql sql/10_tablas/09_auditoria_reportes/registro_acceso_datos.sql"
cp -r src/antes src/vuelta; for f in $ARREGLO; do git -C "$REPO" show "$PASE:$f" > "src/vuelta/$f"; done; chmod -R a+rX src/vuelta
# GitHub local: «test» arranca en la version vieja, y se mueve con sim/fusionar y sim/deshacer
git init -q --bare gh.git; G=$(git -C "$REPO" rev-parse --path-format=absolute --git-common-dir); echo "$G/objects" > gh.git/objects/info/alternates; [ ! -f "$G/shallow" ] || cp "$G/shallow" gh.git/
git -C gh.git config uploadpack.allowAnySHA1InWant true; git -C gh.git update-ref refs/heads/test "$ANTES"; git -C gh.git update-ref refs/heads/guia "$GUIA"
git init -q repo; echo "$G/objects" > repo/.git/objects/info/alternates; [ ! -f "$G/shallow" ] || cp "$G/shallow" repo/.git/
git -C repo remote add origin "$R/gh.git"; git -C repo checkout -q "$ANTES"
echo "git -C $R/gh.git update-ref refs/heads/test $PASE" > sim/fusionar; git -C gh.git update-ref refs/heads/test "$PASE"; cat > sim/deshacer <<X
# como «git revert» en GitHub: un commit nuevo con el contenido de antes
export GIT_AUTHOR_NAME=s GIT_AUTHOR_EMAIL=s@example.com GIT_COMMITTER_NAME=s GIT_COMMITTER_EMAIL=s@example.com; G=$R/gh.git
A=\$(export GIT_INDEX_FILE=$R/indice-vuelta; git -C \$G read-tree $ANTES; for f in $ARREGLO; do git -C \$G update-index --add --cacheinfo "100644,\$(git -C \$G rev-parse $PASE:\$f),\$f"; done; git -C \$G write-tree)
[ "\$(git -C \$G rev-parse test^{tree})" = "\$A" ] || git -C \$G update-ref refs/heads/test "\$(git -C \$G commit-tree \$A -p test -m deshacer)"
X
cp repo/despliegue/host/*.sh repo/despliegue/host/*.py bin/; echo 'PAGOS_DE_PRUEBA=true' > bin/construir-movil-web.sh
echo "$ANTES" | tee ultimo-construido > desplegados; touch logs/autodespliegue.log
T=$(mktemp -d); git -C "$REPO" archive "$ANTES" | tar -x -C "$T"; { python3 -B "$T/scripts/listar_topicos.py"; echo aportaya.identidad.revocacion; } | sort -u > sim/topicos; rm -rf "$T"
for s in $(ls repo/servicios) gateway alarmas prometheus; do echo "$s-abcdefghijklmnopqrstuvwx-123456789 si"; done > sim/contenedores
# Como TEST desde el 1/1: quedo el trabajo de esquema del intento que fallo (salida 3), y sus rastros.
echo "esquema-abcdefghijklmnopqrstuvwx-123456789 no" >> sim/contenedores
printf '%s\n' 'ERROR:  partition "bitacora_evento_202801" would overlap partition "bitacora_evento_202712"' '[2027-01-01T10:52:00] SIN DESPLEGAR 5d3446e - esquema: FRENADO' >> logs/autodespliegue.log
echo "${ANTES:0:7}:1" > ultimo-fallido
printf 'interruptor aportaya.%s\n' socios.retiros.habilitados=false transferencia.exigir-segundo-factor=true compra.exigir-segundo-factor=true cuenta-destino.exigir-segundo-factor=true contabilidad.consumo-de-asientos.habilitado=true contabilidad.consumo-de-socios.habilitado=true modelo-a.habilitado=false dinero-real.habilitado=false garantia.reemplazo-y-disolucion.habilitado=false grupos.reemplazo-y-disolucion.habilitado=false grupos.traspaso-de-cupo.habilitado=false entrega-reenvio.habilitado=false > sim/interruptores
printf '%s_EXIGIR_SEGUNDO_FACTOR=true\n' TRANSFERENCIA COMPRA CUENTA_DESTINO > sim/variables
{ printf '%s=(cargada)\n' ARCHIVOS_USUARIO ARCHIVOS_CLAVE URL_BACKOFFICE CONTACTO_LLAVES CONTACTO_LLAVE_VIGENTE INVITACIONES_CLAVE MFA_LLAVES MFA_LLAVE_VIGENTE SEGURIDAD_PIMIENTA SOCIOS_CUENTAS_PIMIENTA PUBLICIDAD_ENTREGA_PEPPER ALARMAS_BD_CLAVE GRAFANA_ADMIN_PASSWORD GMAIL_CLIENT_ID GMAIL_CLIENT_SECRET GMAIL_REFRESH_TOKEN GMAIL_FROM_EMAIL APORTAYA_CORS_ORIGENES SALDO_MAXIMO_BILLETERA_BOB DOCUMENTO_HUELLA_CLAVE CRIBADO_HUELLA_CLAVE ERP_LLAVE_CIFRADO_CUENTAS
  printf '%s\n' PERFIL_SPRING=local CRIBADO_LISTAS_SIMULADAS=true CRIBADO_DOBLE_DISPONIBLE=true SOCIOS_KYB_NIVEL_KYC_MINIMO=BASICO CONSUMO_DE_ASIENTOS_HABILITADO=true CONSUMO_DE_SOCIOS_HABILITADO=true NOTIFICACIONES_DESPACHO_HABILITADO=true TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR=true COMPRA_EXIGIR_SEGUNDO_FACTOR=true RETIRO_DESEMBOLSO_MODO=prueba CUENTA_LOGICA_BANCO_PROPIO_BOB=1.1.04 NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api NOTIFICATION_EMAIL_PROVIDER=gmail_api
  for x in GRUPOS ENTREGAS INVERSIONES GARANTIA KYC NUCLEO_FINANCIERO ERP CUMPLIMIENTO PUBLICIDAD TRANSPARENCIA APORTES NOTIFICACIONES ALARMAS; do printf "${x}_SERVICIO_%s=(cargada)\n" TELEFONO CLAVE TOTP_SEMILLA; done; } > sim/coolify.env
cp "$YO/docker" "$YO/reconstruir" fake/
# La configuracion de Prometheus en la carpeta de Coolify: atrasada respecto del repositorio, que es el caso que el pase corrige.
mkdir app; { echo '# copia atrasada'; git -C "$REPO" show "$ANTES:despliegue/observabilidad/prometheus.yml"; } > app/prometheus.yml
printf '#!/bin/bash\ncase "$*" in *is-active*) shift; for u in "$@"; do echo inactive; done;; *list-timers*) echo aportaya-autodespliegue.timer;; esac\n' > fake/systemctl
printf '#!/bin/bash\n[ "$1" = "+%%-H" ] && { cat /opt/aportaya/sim/hora 2>/dev/null || echo 8; exit; }\nexec /usr/bin/date "$@"\n' > fake/date # siempre de maniana: otra hora: sim/hora
printf '#!/bin/bash\nexec /usr/bin/sleep 0.2\n' > fake/sleep
cat > fake/curl <<'C'
#!/bin/bash
case "$*" in *sslip.io* | *161.97.*) echo "$*" >> /opt/aportaya/sim/llamo-a-test; exit 7 ;; esac # nunca, desde un ensayo
abierta() { grep -q "^gateway-.* si$" /opt/aportaya/sim/contenedores; } # con la entrada cerrada, nadie contesta
case "$*" in *api.github.com*/actions*) echo '{"total_count":0,"workflow_runs":[]}' ;; # el CI real no entra al ensayo: el resultado no puede depender de lo que haya hoy en GitHub
  *releases*) printf ' "target_commitish": "%s",\n "browser_download_url": "https://x/a.apk"\n' "$(git -C /opt/aportaya/gh.git rev-parse refs/heads/test)" ;;
  *a.apk*) printf PK ;; *"sin sesion"*) abierta && echo '401 sin sesion' || echo '000 sin sesion' ;; *http_code*) abierta && echo "200 ${@: -1}" || echo "000 ${@: -1}" ;; *) exec /usr/bin/curl "$@" ;; esac
C
chmod +x fake/*
echo "export PATH=$R/venv/bin:$R/fake:\$PATH SIM=$R/sim SIM_ANTES=$ANTES DOCKER_REAL=$(command -v docker) PASE_ESPERA=0 DOMINIO_DE_TEST=ensayo.invalid; cd $R" > sim/entorno
python3 -m venv venv && venv/bin/pip -q install argon2-cffi cryptography
bash "$YO/instalar-simulado.sh" "$GUIA"
