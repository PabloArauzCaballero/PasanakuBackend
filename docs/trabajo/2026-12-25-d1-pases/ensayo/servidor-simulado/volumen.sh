#!/usr/bin/env bash
# El paso 4-B mira que la base siga usando su volumen. Corre solo ese comando, con Docker y PostgreSQL de verdad. Lo llama frenos.sh.
. /opt/aportaya/sim/entorno; P=$(cat pase/PASE); DR=$DOCKER_REAL
huella() { (cd pase && cut -c67- huella | xargs sha256sum > .h && mv .h huella); }
cp pase/bloques/indice.tsv sim/indice-vol
N=$(basename "$(grep -l '^proteger_pg$' pase/bloques/[0-9]*.sh | head -1)" .sh); grep -P "^$N\t" sim/indice-vol > pase/bloques/indice.tsv; huella
compose() { "$DR" compose -p pgserv -f pg/docker-compose.yml "$@" > /dev/null 2>&1; }
lista() { for _ in $(/usr/bin/seq 120); do "$DR" exec aportaya-postgres pg_isready -h 127.0.0.1 -q > /dev/null 2>&1 && return; /usr/bin/sleep 0.5; done; echo "MAL  la base no volvio"; }
sin_init() { sed -i '/init: true/d' pg/docker-compose.yml; compose up -d; lista; }
con_init() { sed -i '/init: true/d' pg/docker-compose.yml; sed -i 's/^  postgres:$/  postgres:\n    init: true/' pg/docker-compose.yml; compose up -d; lista; }
printf "services:\n  postgres:\n    volumes: ['otro:/var/lib/postgresql/data']\nvolumes:\n  otro: {external: true, name: pgserv_otro}\n" > sim/otro-volumen.yml
copiar="$DR stop aportaya-postgres > /dev/null; $DR volume rm pgserv_otro > /dev/null 2>&1; $DR volume create pgserv_otro > /dev/null; $DR run --rm -v pgserv_datos:/a -v pgserv_otro:/b postgres:16 sh -c 'cp -a /a/. /b/'"
# un docker que, al levantar la base, la levanta sobre una copia de su volumen: mismos datos, otro volumen
cat > sim/otro-docker <<X
#!/usr/bin/env bash
if [ "\$1" = compose ] && [[ " \$* " == *" up "* ]]; then
  [ -e $PWD/sim/copiado ] || { $copiar; touch $PWD/sim/copiado; }
  A=(); for x in "\$@"; do A+=("\$x"); [[ \$x != */docker-compose.yml ]] || A+=(-f $PWD/sim/otro-volumen.yml); done
  exec "$DR" "\${A[@]}"
fi
exec "$DR" "\$@"
X
chmod +x sim/otro-docker
ver() { # nombre · SEGUIR o PARAR · lo que tiene que decir el comando
  rm -f pase/estado/* respaldos/pase/cerrar-[0-9]*.txt; for e in preparar canales; do echo "SEGUIR $P $(/usr/bin/date +%s) x" > pase/estado/$e; done
  local r m=MAL; r=$(echo CERRAR | bash pase/pase.sh cerrar 2>&1 | grep -E '^(PARAR|SEGUIR)' | head -1)
  [[ $r == "$2"* ]] && grep -qs -- "$3" respaldos/pase/cerrar-[0-9]*.txt && m=bien
  printf '%-4s %-52s %s\n' "$m" "$1" "$(cat respaldos/pase/cerrar-[0-9]*.txt 2> /dev/null | grep -E 'SEGUIR|PARAR' | tail -1 | cut -c1-160)"; }
entrada() { docker "$1" $(docker ps -aq --filter name='^gateway-') > /dev/null; }
montajes() { "$DR" inspect -f '{{range .Mounts}}{{println .Name .Source}}{{end}}' aportaya-postgres | grep . | sort; }
# como queda el archivo de un pase anterior: sus montajes, sus cantidades y ningun codigo
viejo() { { echo "$1"; printf '%s\n%s|%s.00\n' "$2" "$2" "$2"; } > respaldos/pg-antes.txt; rm -f respaldos/pg-antes.clave; }
anotado() { cp respaldos/pg-antes.txt sim/pga; cp respaldos/pg-antes.clave sim/pgc; }
como_estaba() { cp sim/pga respaldos/pg-antes.txt; cp sim/pgc respaldos/pg-antes.clave; }
personas() { awk -v d="$1" '!/ / && !v {print $0 + d; v = 1; next} 1' sim/pga > respaldos/pg-antes.txt; } # cambia cuantas personas habia anotadas
echo "== la base y su volumen"
# como esta TEST hoy: protegida desde el comienzo y con el archivo del pase anterior todavia ahi
con_init; entrada start; entrada stop; V=$(montajes)
viejo "$V" 1; ver "ya protegida, archivo viejo con menos datos" SEGUIR 'ya estaba protegida'
viejo "$V" 999999; ver "ya protegida, archivo viejo con mas datos" SEGUIR 'ya estaba protegida'
viejo "otro_volumen /otro" 1; ver "ya protegida, archivo viejo de otro volumen" PARAR 'no usa el mismo volumen'
sin_init; ver "sin proteger, mismo volumen" SEGUIR 'MISMA BASE'
sin_init; rm -f sim/copiado; DOCKER_REAL=$PWD/sim/otro-docker ver "la base vuelve con otro volumen y los mismos datos" PARAR 'no es la misma base'
compose up -d; lista; "$DR" volume rm pgserv_otro > /dev/null 2>&1
sin_init; ver "otra vez en su volumen" SEGUIR 'MISMA BASE'; anotado
ver "ya protegida, igual que antes" SEGUIR 'ya estaba protegida'
eval "$copiar"; "$DR" compose -p pgserv -f pg/docker-compose.yml -f sim/otro-volumen.yml up -d > /dev/null 2>&1; lista; ver "ya protegida, con otro volumen" PARAR 'no usa el mismo volumen'
compose up -d; lista; "$DR" volume rm pgserv_otro > /dev/null 2>&1
personas 1; ver "ya protegida, faltan datos y TEST sigue cerrado" PARAR 'menos datos'
personas -1; ver "ya protegida, hay mas datos y TEST sigue cerrado" SEGUIR 'ya estaba protegida'
personas 1; entrada start; entrada stop; ver "TEST se abrio desde entonces: no se cuentan datos" SEGUIR 'ya estaba protegida'
como_estaba; cp sim/indice-vol pase/bloques/indice.tsv; huella
