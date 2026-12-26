# las 17 con el Dockerfile real, de a una, jOOQ contra una base viva con el esquema nuevo
W=$S/pase/w-nuevo; B=s1-build; docker rm -f $B >/dev/null 2>&1
docker run -d --name $B -p 127.0.0.1:5450:5432 -e POSTGRES_USER=pasanaku -e POSTGRES_PASSWORD=ensayo -e POSTGRES_DB=pasanaku -e POSTGRES_INITDB_ARGS='--encoding=UTF8 --locale=C' postgres:16 -c fsync=off >/dev/null
until docker exec $B psql -h 127.0.0.1 -U pasanaku -tAc 'select 1' >/dev/null 2>&1; do sleep 1; done
docker cp $W/sql $B:/sql >/dev/null; docker exec -w /sql $B psql -U pasanaku -d pasanaku -v ON_ERROR_STOP=1 -q -f aplicar.sql >/dev/null 2>&1 || echo "FALLA esquema"
T=$(date +%s); for s in ${SOLO:-$(ls $W/servicios)}; do t=$(date +%s)
 docker build --network host -f $S/real/Dockerfile --build-arg SERVICIO=$s --build-arg BD_URL_ADMIN=jdbc:postgresql://127.0.0.1:5450/pasanaku --build-arg BD_CLAVE_ADMIN=ensayo --build-arg http_proxy=$HTTPS_PROXY --build-arg https_proxy=$HTTPS_PROXY -t s1-real/$s:x $W > $S/real/$s.log 2>&1; rc=$?
 echo "$s rc=$rc $(( $(date +%s)-t ))s"; [ $rc = 0 ] || break; done; echo "total $(( $(date +%s)-T ))s"; docker rm -f $B >/dev/null; echo fin
