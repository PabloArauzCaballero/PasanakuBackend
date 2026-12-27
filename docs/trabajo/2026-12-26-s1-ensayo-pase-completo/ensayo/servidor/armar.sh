#!/usr/bin/env bash
# Le da forma de servidor al ensayo que quedo en marcha (repetir.sh con DEJAR=1), para correr pase.sh TAL CUAL.
#   S=<carpeta del ensayo> bash armar.sh <sha-viejo> <sha-nuevo> <sha-de-la-guia>
# REAL: los 17 servicios, Kong, Kafka, PostgreSQL, PgBouncer, los guiones del servidor, el vigia, git y los bloques de la guia.
# SIMULADO: Coolify (php + artisan), systemctl, la publicacion de la app y la CI en GitHub (curl), y la construccion de imagenes:
#   se usan las ya compiladas de cada commit; las webs y la app son imagenes de relleno.
set -euo pipefail
: "${S:?falta S}"; VIEJO=$(git rev-parse "$1^{commit}"); NUEVO=$(git rev-parse "$2^{commit}"); GUIA=$(git rev-parse "$3^{commit}")
AQUI=$(cd "$(dirname "$0")" && pwd); REPO=$(git -C "$AQUI" rev-parse --show-toplevel); R=/opt/aportaya; F=$S/servidor
[ ! -e $R ] || [ -e $R/.ensayo ] || { echo "PARAR: $R existe y no es de este ensayo"; exit 1; }
rm -rf $R "$F"; mkdir -p $R/{bin,respaldos,logs,secretos,vigia,pase/estado} "$F/bin" "$F/timers"; touch $R/.ensayo; chmod 700 $R/secretos
. "$S/funciones.sh"; R=/opt/aportaya
# git: un remoto local con su rama test, que «la orquestadora» mueve con fusionar.sh y deshacer.sh
git init -q --bare "$F/remoto.git"; C=$(git -C "$REPO" rev-parse --path-format=absolute --git-common-dir)
# comparte los objetos del clon (solo los lee) y copia su limite de historia: asi sirve tambien con un clon superficial
echo "$C/objects" > "$F/remoto.git/objects/info/alternates"; [ ! -e "$C/shallow" ] || cp "$C/shallow" "$F/remoto.git/shallow"
PASE=$(git -C "$REPO" show "$GUIA:docs/trabajo/2026-12-25-d1-pases/guiones/PASE" | tr -d "[:space:]")
for x in "test $VIEJO" "pase $NUEVO" "codigo-de-la-guia $PASE" "claude/s2-guia-pase-completo-20261226 $GUIA"; do git -C "$F/remoto.git" update-ref "refs/heads/${x% *}" "${x#* }"; done
git -C "$F/remoto.git" config uploadpack.allowAnySHA1InWant true; git -C "$F/remoto.git" symbolic-ref HEAD refs/heads/test
echo "[2026-12-25T20:00:00] listo en ${VIEJO:0:7}" > $R/logs/autodespliegue.log
git clone -q "$F/remoto.git" $R/repo; echo "$VIEJO" > $R/ultimo-construido; echo "$VIEJO" > $R/desplegados
git -C "$REPO" archive "$VIEJO" despliegue/host | tar -x -C "$F"; for g in reconstruir-si-cambio.sh imagenes.sh volver-a.sh vigia.sh kafka_estado.py registrar-operacion.sh; do install -m 755 "$F/despliegue/host/$g" $R/bin/$g; done
# nombres y red del servidor, sobre los contenedores que ya corren
cat > "$F/nombres.sh" <<'N'
for x in postgres kafka pgbouncer minio redis; do docker inspect aportaya-$x >/dev/null 2>&1 || docker rename aportaya-d3-infra-$x-1 aportaya-$x; done
for c in $(docker ps -a --filter label=com.docker.compose.project=aportaya-d3 --format '{{.Names}}' | grep '^aportaya-d3-'); do n=${c#aportaya-d3-}; docker rm -f "${n%-1}-ensayo00000000000000000" >/dev/null 2>&1; docker rename "$c" "${n%-1}-ensayo00000000000000000"; done
docker network inspect aportaya-interna >/dev/null 2>&1 || docker network create aportaya-interna >/dev/null
docker network connect --alias postgres --alias aportaya-postgres aportaya-interna aportaya-postgres 2>/dev/null; true
N
bash "$F/nombres.sh"; cp "$ENVF" "$F/variables.env"; chmod 644 "$F/variables.env"
cp "$P"/secretos/*.env $R/secretos/ 2>/dev/null || true
docker rm -f coolify >/dev/null 2>&1 || true
docker run -d --name coolify -w /app -v "$AQUI/artisan:/app/artisan:ro" -v "$F/variables.env:/variables.env:ro" mirror.gcr.io/library/php:8.3-cli-alpine sleep infinity >/dev/null
for i in backoffice web portal-socios movil-web; do docker tag mirror.gcr.io/library/php:8.3-cli-alpine aportaya/$i:test; done
for i in esquema kong $(ls $R/repo/servicios); do docker tag aportaya/$i:s1-${VIEJO:0:12} aportaya/$i:test; done
# las piezas del servidor que no estan en el repositorio
cat > $R/bin/construir.sh <<C
#!/usr/bin/env bash
s=\$1; c=\$(git -C $R/repo rev-parse --short=12 HEAD); docker tag aportaya/\$s:s1-\$c aportaya/\$s:test && echo "\$s: imagen ya compilada de \$c"
C
printf '#!/bin/sh\nexit 0\n' > $R/bin/generar-clientes.sh; cp $R/bin/generar-clientes.sh $R/bin/construir-movil-web.sh
cat > $R/bin/disparar-despliegue.sh <<C
#!/usr/bin/env bash
# Coolify simulado: levanta el compose de la rama con las imagenes :test y las variables cargadas, como un redespliegue.
export S=$S; . $S/funciones.sh; cd $R/repo; A=\$(git rev-parse HEAD)
rm -rf $F/arbol; mkdir -p $F/arbol; git archive HEAD | tar -x -C $F/arbol
docker exec coolify touch /desplegando; cd $F/arbol
docker ps -aq --filter label=com.docker.compose.project=aportaya-d3 | xargs -r docker rm -f >/dev/null
export D3_PUERTO_PG=5444 D3_PUERTO_PGBOUNCER=6444 D3_PUERTO_GATEWAY=18080 D3_XMX=256m D3_MEM=512m
docker compose -p aportaya-d3 --env-file $F/variables.env -f docker-compose.coolify.yml -f despliegue/ensayos/arranque/servicios.override.yml -f \$D1/ensayo/identidad.override.yml up -d --remove-orphans; r=\$?
bash $F/nombres.sh; docker exec coolify rm -f /desplegando; exit \$r
C
chmod +x $R/bin/*.sh
# systemctl: encendido o apagado, en archivos. El vigia lo hace andar vigia-andando.sh mientras su timer este encendido.
cat > "$F/bin/systemctl" <<C
#!/usr/bin/env bash
[ \$1 != list-timers ] || { for f in $F/timers/*; do [ -e "\$f" ] && echo "\$(basename "\$f")"; done; exit 0; }
a=\$1; shift; r=0; for u in "\$@"; do case \$u in -*) continue ;; esac; f=$F/timers/\$u
case \$a in start|enable) touch \$f ;; stop|disable) rm -f \$f ;; is-active) [ -e \$f ] && echo active || { echo inactive; r=3; } ;; esac; done; exit \$r
C
cat > "$F/bin/curl" <<C
#!/usr/bin/env bash
# GitHub simulado: la app publicada del codigo que esta en test, y nada mas. El resto va al curl de verdad.
case "\$*" in
  *releases\?per_page*) t=\$(git -C $F/remoto.git rev-parse test); printf '    "target_commitish": "%s",\n        "browser_download_url": "https://ensayo.invalid/app.apk"\n' \$t ;;
  *ensayo.invalid/app.apk*) printf PK ;;
  # TEST de verdad no se toca: su direccion se contesta aca, y todo lo que no sea esta maquina o la API publica de GitHub se niega.
  *sslip.io*) a=(); for x in "\$@"; do case \$x in https://api.*sslip.io/*) x=http://127.0.0.1:18080/\${x#*sslip.io/} ;; https://*sslip.io*) x=http://127.0.0.1:18080/api/v1/version ;; esac; a+=("\$x"); done; exec /usr/bin/curl "\${a[@]}" ;;
  *127.0.0.1* | *localhost* | *api.github.com*) exec /usr/bin/curl "\$@" ;;
  *) echo "curl del ensayo: direccion no permitida" >&2; exit 7 ;;
esac
C
cat > "$F/bin/docker" <<C
#!/usr/bin/env bash
# Solo cambia «build»: esquema y kong salen de lo ya compilado para el commit; las webs llevan la etiqueta que se controla.
D=$(command -v docker); [ "\$1" = build ] || exec \$D "\$@"
t=\$(printf '%s\n' "\$@" | grep -A1 -x -- -t | tail -1); i=\${t#aportaya/}; i=\${i%%:*}; c=\$(git -C $R/repo rev-parse HEAD)
case \$i in esquema|kong) \$D tag aportaya/\$i:s1-\${c:0:12} \$t ;; *) echo 'FROM mirror.gcr.io/library/php:8.3-cli-alpine' | \$D build -q --label aportaya.commit=\$c -t \$t - ;; esac
C
chmod +x "$F"/bin/*; touch "$F/timers/aportaya-autodespliegue.timer" "$F/timers/aportaya-vigia.timer"
cat > "$F/vigia-andando.sh" <<C
#!/usr/bin/env bash
# El vigia REAL, cada 20 segundos en vez de cada minuto o mas, mientras su timer este encendido.
. $F/ambiente.sh; while [ -e $R/.ensayo ]; do [ -e $F/timers/aportaya-vigia.timer ] && bash $R/bin/vigia.sh >> $F/vigia.log 2>&1; sleep 20; done
C
cat > "$F/ambiente.sh" <<C
export PATH=$F/bin:\$PATH APORTAYA_REPO_URL=$F/remoto.git S=$S PASE_ESPERA=5 DOMINIO_DE_TEST=ensayo.sslip.io
fusionar() { git -C $F/remoto.git update-ref refs/heads/test $NUEVO; }; deshacer() { git -C $F/remoto.git update-ref refs/heads/test $VIEJO; }
C
cat > "$F/etapa.sh" <<C
#!/usr/bin/env bash
# etapa.sh <etapa> [palabra]: corre pase.sh como lo haria la persona
. $F/ambiente.sh; cd $R; t=\$(date +%s); echo "\${2:-}" | bash pase/pase.sh \$1; echo "salida \$? · \$(( \$(date +%s)-t ))s"
C
. "$F/ambiente.sh"; cd $R && git -C repo fetch -q origin "$GUIA" && git -C repo show "$GUIA:docs/trabajo/2026-12-25-d1-pases/guiones/instalar.sh" | bash -s "$GUIA"
