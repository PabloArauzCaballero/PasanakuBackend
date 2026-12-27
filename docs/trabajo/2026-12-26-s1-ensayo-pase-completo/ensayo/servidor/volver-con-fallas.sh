#!/usr/bin/env bash
# La etapa «volver» entera, con el pase ya desplegado: respaldo ausente, cortado, y sano con el vigia REAL andando.
#   S=<carpeta> bash volver-con-fallas.sh
AQUI=$(cd "$(dirname "$0")" && pwd); . "$AQUI/comun.sh"; . "$S/servidor/ambiente.sh"; cd /opt/aportaya; F=$S/servidor
D=$(cut -d' ' -f1 respaldos/pase-en-curso.txt); cp "$D" "$S/sano.dump"; PAL=${PAL:-BORRAR LO NUEVO}
estado() { echo "   base en uso: $(cuenta) · bases: $(q "select string_agg(datname,' ' order by datname) from pg_database where datname like 'pasanaku%'" postgres) · con este pase: $(q "select to_regclass('nucleo_financiero.devolucion_de_movimiento') is not null")"; echo "   entrada: $(docker ps -q --filter name='^gateway-' | wc -l) · servicios: $(docker ps --format '{{.Names}}' | grep -cE "^($(ls repo/servicios | paste -sd'|'))-") · vigia: $(systemctl is-active aportaya-vigia.timer), mantenimiento $([ -e vigia/mantenimiento ] && echo si || echo no)"; }
echo "== antes"; estado
systemctl start aportaya-vigia.timer; rm -f vigia/mantenimiento # el vigia prendido, como despues de «abrir»
pgrep -f vigia-andando.sh >/dev/null || (setsid nohup bash "$F/vigia-andando.sh" >/dev/null 2>&1 &)
for caso in ausente cortado; do
  cp "$S/sano.dump" "$D"; [ $caso = ausente ] && rm "$D" || truncate -s $(($(stat -c %s "$D") * 6 / 10)) "$D"
  echo "== respaldo $caso, con el vigia prendido"; etapa volver "$PAL" 2>&1 | grep -vE '^ *$' | cut -c1-200 | tail -9; estado
done
cp "$S/sano.dump" "$D"; systemctl start aportaya-vigia.timer; rm -f vigia/mantenimiento
echo "== respaldo sano, con el vigia prendido"; ( sleep "${DESHACER_A:-45}"; deshacer; echo "   (la fusion se deshizo)" ) &
etapa volver "$PAL" 2>&1 | grep -vE '^ *$' | cut -c1-200 | tail -14; huellas pasanaku > "$S/en-uso.txt"; wait; abierto; estado
echo "   respaldo contra la base en uso:"; q 'create database mirar' postgres >/dev/null; docker exec -i aportaya-postgres pg_restore -U pasanaku -d mirar < "$D"; echo "   respaldo: $(cuenta mirar)"; huellas mirar > "$S/del-respaldo.txt"
echo "   tabla por tabla: $(wc -l < "$S/del-respaldo.txt") lineas, $(grep -cE '^[a-z_]+[.]' "$S/del-respaldo.txt") tablas; distintas:"; diff "$S/del-respaldo.txt" "$S/en-uso.txt" | grep '^[<>]' | cut -c1-140 | head -40
docker exec aportaya-postgres dropdb -U pasanaku mirar
echo "== el vigia, durante todo esto"; tail -n "${LINEAS:-12}" "$F/vigia.log" | cut -c1-200
