#!/bin/bash
# Evidencia R1 de #620: base vacia (head) vs base existente (origin/dev -> head). Requiere el sql de origin/dev
# exportado en /tmp/claude-0/sp/dev/sql (git archive origin/dev sql | tar -x -C ...) y PG16 en 127.0.0.1:55432.
# uso: deriva.sh <dir_sql_head>  — crea base vacia y base existente(dev->head), compara catalogo
set -u
H=$1; P="psql -h 127.0.0.1 -p 55432 -U postgres -v ON_ERROR_STOP=1 -q"
export PGPASSWORD=postgres
for db in vacia existente; do $P -d postgres -c "DROP DATABASE IF EXISTS $db" -c "CREATE DATABASE $db"; done
$P -d vacia -f $H/aplicar.sql >/tmp/claude-0/sp/ap_vacia.log 2>&1; echo "aplicar head en vacia EXIT=$?"
$P -d vacia -f $H/60_semillas/sembrar.sql >/tmp/claude-0/sp/se_vacia.log 2>&1; echo "sembrar head en vacia EXIT=$?"
$P -d existente -f /tmp/claude-0/sp/dev/sql/aplicar.sql >/tmp/claude-0/sp/ap_dev.log 2>&1; echo "aplicar DEV en existente EXIT=$?"
$P -d existente -f /tmp/claude-0/sp/dev/sql/60_semillas/sembrar.sql >/tmp/claude-0/sp/se_dev.log 2>&1; echo "sembrar DEV en existente EXIT=$?"
$P -d existente -f $H/aplicar.sql >/tmp/claude-0/sp/ap_exist.log 2>&1; echo "aplicar head sobre existente EXIT=$?"
$P -d existente -f $H/60_semillas/sembrar.sql >/tmp/claude-0/sp/se_exist.log 2>&1; echo "sembrar head sobre existente EXIT=$?"
Q="SELECT n.nspname||'.'||c.relname||' '||pg_get_indexdef(i.indexrelid) FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname NOT IN ('pg_catalog','information_schema','pg_toast') UNION ALL SELECT n.nspname||'.'||t.relname||' '||co.conname||' '||pg_get_constraintdef(co.oid) FROM pg_constraint co JOIN pg_class t ON t.oid=co.conrelid JOIN pg_namespace n ON n.oid=t.relnamespace WHERE n.nspname NOT IN ('pg_catalog','information_schema') UNION ALL SELECT n.nspname||'.'||c.relname||' TRIGGER '||tg.tgname||' '||pg_get_triggerdef(tg.oid) FROM pg_trigger tg JOIN pg_class c ON c.oid=tg.tgrelid JOIN pg_namespace n ON n.oid=c.relnamespace WHERE NOT tg.tgisinternal ORDER BY 1"
$P -d vacia -At -c "$Q" > /tmp/claude-0/sp/cat_vacia.txt
$P -d existente -At -c "$Q" > /tmp/claude-0/sp/cat_exist.txt
echo "--- diff catalogo (indices+constraints+triggers) vacia vs existente:"
diff /tmp/claude-0/sp/cat_vacia.txt /tmp/claude-0/sp/cat_exist.txt; echo "diff EXIT=$?"
for db in vacia existente; do
  PGOPTIONS="-c app.entorno=dev" $P -d $db -f $H/61_dev/sembrar_dev.sql >/tmp/claude-0/sp/dev_$db.log 2>&1; echo "sembrar_dev en $db EXIT=$?"
done
