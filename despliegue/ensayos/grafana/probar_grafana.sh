#!/usr/bin/env bash
# Ensaya despliegue/coolify/grafana.yml detras de un Traefik con HTTPS y certificado de prueba. Todo descartable y sintetico.
#   probar_grafana.sh            (levanta tambien un Prometheus propio)
#   CONSERVAR=1 probar_grafana.sh   (al terminar detiene todo y no borra nada)
#   PROMETHEUS=<contenedor> probar_grafana.sh   (usa uno que ya corre, con metricas de verdad)
set -uo pipefail
R=$(cd "$(dirname "$0")/../../.." && pwd); T=$(mktemp -d); export COMPOSE_PROJECT_NAME=ensayo-grafana-$$
H=grafana.ensayo.test; PTO=${PUERTO:-18443}; MAL=0; PROPIO=; REDES=
ver() { if [ "$2" = "$3" ]; then echo "BIEN $1: $2"; else echo "MAL  $1: dio «$2», se esperaba «$3»"; MAL=$((MAL+1)); fi; }
clave() { head -c 24 /dev/urandom | base64 | tr -d '/+='; }
export GRAFANA_URL=https://$H:$PTO GRAFANA_ADMIN_USER=operacion GRAFANA_ADMIN_PASSWORD GRAFANA_SECRET_KEY; GRAFANA_ADMIN_PASSWORD=$(clave); GRAFANA_SECRET_KEY=$(clave)
# Nombres propios de red y volumen: nunca los del servidor.
sed "s/name: coolify\$/name: ensayo-publica-$$/; s/name: aportaya-metricas\$/name: ensayo-metricas-$$/; s/name: aportaya-datos-grafana-publico\$/name: $COMPOSE_PROJECT_NAME-datos/" "$R/despliegue/coolify/grafana.yml" > "$T/g.yml"
dc() { docker compose --project-directory "$R" -f "$T/g.yml" "$@"; }
fin() {
  if [ -n "${CONSERVAR:-}" ]; then dc stop >/dev/null 2>&1; docker stop ensayo-traefik-$$ ${PROPIO:-} >/dev/null 2>&1; echo "detenido, sin borrar: $COMPOSE_PROJECT_NAME, $T"; return; fi
  dc down -v >/dev/null 2>&1; docker rm -f ensayo-traefik-$$ ${PROPIO:-} >/dev/null 2>&1; [ -n "${PROMETHEUS:-}" ] && docker network disconnect ensayo-metricas-$$ "$PROMETHEUS" 2>/dev/null; docker network rm $REDES >/dev/null 2>&1; rm -rf "$T"; }
trap fin EXIT
for v in GRAFANA_URL GRAFANA_ADMIN_USER GRAFANA_ADMIN_PASSWORD GRAFANA_SECRET_KEY; do
  ver "sin $v no arranca" "$(env -u $v docker compose --project-directory "$R" -f "$T/g.yml" config 2>&1 | grep -c "falta $v")" 1
done
corta() { # el arranque de verdad, con una clave de 5 letras
  docker run --rm --entrypoint sh -e GF_SECURITY_ADMIN_PASSWORD=admin -e GF_SECURITY_SECRET_KEY="$GRAFANA_SECRET_KEY" grafana/grafana:13.3.1 \
    -c "$(docker compose --project-directory "$R" -f "$T/g.yml" config --format json | python3 -c 'import json,sys; print(json.load(sys.stdin)["services"]["grafana"]["entrypoint"][2].replace("$$","$").replace("sleep 30; ",""))')" 2>&1 | grep -c "no arranca"
}
ver "una clave corta no arranca" "$(corta)" 1
for n in ensayo-publica-$$ ensayo-metricas-$$; do docker network create $n >/dev/null && REDES="$REDES $n"; done
if [ -n "${PROMETHEUS:-}" ]; then docker network connect --alias prometheus ensayo-metricas-$$ "$PROMETHEUS"; else
  PROPIO=ensayo-prometheus-$$; docker run -d --name $PROPIO --network ensayo-metricas-$$ --network-alias prometheus prom/prometheus:v3.1.0 >/dev/null; fi
# condicion, no tiempo fijo: que ya tenga alguna serie
[ -n "$PROPIO" ] && until docker exec $PROPIO wget -q -O - 'http://127.0.0.1:9090/api/v1/query?query=up' 2>/dev/null | grep -q '"value"'; do sleep 1; [ $((INTENTOS=${INTENTOS:-0}+1)) -gt 40 ] && break; done
openssl req -x509 -newkey rsa:2048 -nodes -days 2 -subj "/CN=$H" -addext "subjectAltName=DNS:$H" -keyout "$T/k.pem" -out "$T/c.pem" 2>/dev/null; chmod 644 "$T"/*.pem; chmod 755 "$T"
cat > "$T/ruta.yml" <<Y
http:
  routers: { g: { rule: "Host(\`$H\`)", entryPoints: [s], service: g, tls: {} } }
  services: { g: { loadBalancer: { servers: [ { url: "http://borde:8080" } ] } } }
tls: { certificates: [ { certFile: /t/c.pem, keyFile: /t/k.pem } ] }
Y
docker run -d --name ensayo-traefik-$$ --network ensayo-publica-$$ -p 127.0.0.1:$PTO:$PTO -v "$T:/t:ro" traefik:v3.5 --entrypoints.s.address=:$PTO --providers.file.filename=/t/ruta.yml >/dev/null
dc up -d --wait >/dev/null 2>"$T/up.log" || { echo "MAL  Grafana no quedo sano"; dc logs --tail 20; exit 1; }
c() { curl -s --noproxy '*' --cacert "$T/c.pem" --resolve $H:$PTO:127.0.0.1 -m 20 "$@"; }
cod() { c -o /dev/null -w '%{http_code}' "$@"; }
U=https://$H:$PTO
echo "== sin entrar"
ver "la portada manda al ingreso" "$(c -o /dev/null -w '%{redirect_url}' $U/)" "$U/login"
ver "consultar sin sesion" "$(cod $U/api/datasources)" 401
ver "consultar metricas sin sesion" "$(cod "$U/api/datasources/proxy/uid/prometheus/api/v1/query?query=up")" 401
ver "registrarse" "$(cod -H 'Content-Type: application/json' -d '{"email":"a@ejemplo.invalid"}' $U/api/user/signup)" 401
ver "usuario y clave en el pedido, sin pantalla" "$(cod -u "$GRAFANA_ADMIN_USER:$GRAFANA_ADMIN_PASSWORD" $U/api/datasources)" 401
for r in /metrics /api/health /healthz /swagger /swagger-ui /avatar/x /api/snapshots //metrics /%6detrics /api/user/password/reset /API/USER/PASSWORD/reset; do
  ver "no llega desde afuera $r" "$(cod --path-as-is "$U$r")" 404
done
pedir_clave() { cod -H "Content-Type: application/json" -d "{\"userOrEmail\":\"$1\"}" $U/api/user/password/send-reset-email; }
ver "recuperar la clave de alguien que existe" "$(pedir_clave "$GRAFANA_ADMIN_USER")" 404
ver "recuperar la clave de alguien que no existe" "$(pedir_clave inventado)" 404
ver "admin con la clave de fabrica" "$(cod -H 'Content-Type: application/json' -d '{"user":"admin","password":"admin"}' $U/login)" 401
echo "== entrando"
printf '{"user":"%s","password":"%s"}' "$GRAFANA_ADMIN_USER" "$GRAFANA_ADMIN_PASSWORD" > "$T/i.json"
ver "ingreso" "$(cod -c "$T/j" -D "$T/h" -H 'Content-Type: application/json' -d @"$T/i.json" $U/login)" 200
ver "cookie segura, oculta al script y estricta" "$(grep -i '^set-cookie: grafana_session=' "$T/h" | grep -i httponly | grep -i '; secure' | grep -ic 'samesite=strict')" 1
ver "obliga https" "$(c -D - -o /dev/null $U/login | grep -ic '^strict-transport-security')" 1
ver "politica de contenido" "$(c -D - -o /dev/null $U/login | grep -ic '^content-security-policy:')" 1
ver "una sola fuente" "$(c -b "$T/j" $U/api/datasources | python3 -c 'import json,sys; print(",".join(d["name"] for d in json.load(sys.stdin)))')" Prometheus
N=$(c -b "$T/j" "$U/api/datasources/proxy/uid/prometheus/api/v1/query?query=count(%7B__name__%3D~%22.%2B%22%7D)" | python3 -c 'import json,sys; r=json.load(sys.stdin)["data"]["result"]; print(r[0]["value"][1] if r else 0)' 2>/dev/null)
ver "lee metricas" "$([ "${N:-0}" -gt 0 ] && echo si || echo no)" si; echo "     series: ${N:-0}"
curl_ds() { c -b "$T/j" -H 'Content-Type: application/json' "$@"; }
curl_ds -d '{"name":"x","type":"prometheus","access":"proxy","url":"http://ensayo-traefik-$$:80","uid":"x"}' $U/api/datasources >/dev/null
ver "ni el administrador llega a otra direccion por Grafana" "$(cod -b "$T/j" $U/api/datasources/proxy/uid/x/api/v1/query?query=up)" 403
ver "tableros publicos" "$(cod -b "$T/j" $U/api/dashboards/uid/x/public-dashboards)" 404
echo "== clave equivocada, muchas veces"
for _ in 1 2 3 4 5; do cod -H 'Content-Type: application/json' -d "{\"user\":\"$GRAFANA_ADMIN_USER\",\"password\":\"mala\"}" $U/login >/dev/null; done
ver "despues de 5 fallos no entra ni con la clave buena" "$(cod -H 'Content-Type: application/json' -d @"$T/i.json" $U/login)" 401
echo "== desde afuera"
G=$(dc ps -q grafana)
ver "puertos publicados por Grafana" "$(docker port "$G" | wc -l)" 0
ver "control: Traefik si llega al borde" "$(docker exec ensayo-traefik-$$ wget -q -T 3 -O - http://borde:8080/login 2>/dev/null | grep -c "<title>")" 1
ver "Traefik no llega a Grafana salteando el borde" "$(docker exec ensayo-traefik-$$ wget -q -T 3 -O - http://grafana:3000/login 2>/dev/null | wc -c)" 0
ver "Traefik no llega a Prometheus" "$(docker exec ensayo-traefik-$$ wget -q -T 3 -O - http://prometheus:9090/-/ready 2>/dev/null | wc -c)" 0
ver "claves en el registro de Grafana" "$(docker logs "$G" 2>&1 | grep -cF -e "$GRAFANA_ADMIN_PASSWORD" -e "$GRAFANA_SECRET_KEY")" 0
ver "errores en el registro" "$(docker logs "$G" 2>&1 | grep -c 'level=error')" 0
docker logs "$G" 2>&1 | grep 'level=error' | cut -c1-220 | head -5
echo "fallas: $MAL"; exit $((MAL > 0))
