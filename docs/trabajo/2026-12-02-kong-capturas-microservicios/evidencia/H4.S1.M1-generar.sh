#!/bin/sh
# H4.S1.M1 — regenera evidencia/H4.S1.M1.txt (lote C). SOLO LECTURA del repo: escribe solo ese .txt y un
# worktree temporal de la rama MVP que borra al salir.
#   cd <raiz del repo> && sh docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-generar.sh
set -u
EV=docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia
REC="$EV/H4.S1.M1-recolector.py"
MVP=${MVP:-origin/claude/nice-mayer-29szbv}
OUT="$EV/H4.S1.M1.txt"
TMP=$(mktemp -d)
trap 'git worktree remove --force "$TMP/mvp" >/dev/null 2>&1; rm -rf "$TMP"' EXIT

{
  echo "# H4.S1.M1 — evidencia (lote C). Generado $(date -u +%Y-%m-%dT%H:%M:%SZ) sobre $(git rev-parse --short=9 HEAD) (rama $(git rev-parse --abbrev-ref HEAD))"
  echo "# Clon superficial: $(git rev-parse --is-shallow-repository) (la historia empieza en $(git log --reverse --format=%cs | head -1); no es el primer commit del repo)"
  echo "\$ python3 -I $REC"
  python3 -I "$REC" > "$TMP/head.txt"; rc=$?
  cat "$TMP/head.txt"
  echo "exit=$rc  (0 = modelo + infraestructura == sql/, sin diferencias)"
  echo
  if git worktree add --detach "$TMP/mvp" "$MVP" >/dev/null 2>&1; then
    echo "# Mismo recolector sobre $MVP ($(git rev-parse --short=9 "$MVP")) — solo el diff, rotulado por el servicio de la seccion (sin ruta:linea)"
    (cd "$TMP/mvp" && python3 -I "$OLDPWD/$REC" > "$TMP/mvp.txt"; echo "exit MVP=$?" > "$TMP/mvp.rc")
    python3 -I - "$TMP/head.txt" "$TMP/mvp.txt" <<'PY'
import re, sys, difflib
def norm(p):
    out, srv = [], "-"
    for l in open(p, encoding="utf-8"):
        l = l.rstrip("\n")
        m = re.match(r"^### (\S+)", l) or re.match(r"^(\S+): tablas de dominio", l)
        if m:
            srv = m.group(1)
        elif l.startswith("== "):
            srv = "(resumen)"
        m2 = re.match(r"^\s+\[([a-z\-]+)\] REFERENCIA", l)
        s = m2.group(1) if m2 else srv
        l = re.sub(r"\s+servicios/\S+:\d+|\s+\(servicios/\S+:\d+\)|\s+scripts/\S+:\d+", "", l)
        out.append(f"{s} | {l}")
    return out
a, b = norm(sys.argv[1]), norm(sys.argv[2])
for d in difflib.unified_diff(a, b, n=0, lineterm=""):
    if d.startswith(("+", "-")) and not d.startswith(("+++", "---")):
        print(("> " if d[0] == "+" else "< ") + d[1:])
PY
    cat "$TMP/mvp.rc"
  else
    echo "# BLOQUEADO: no se pudo crear el worktree de $MVP (git fetch origin ${MVP#origin/})"
  fi
  echo
  echo "# Productores buscados para los consumidores huérfanos"
  echo "\$ grep -rn 'periodo_recaudado\\|derecho_cedido' servicios/*/src/main"
  grep -rn 'periodo_recaudado\|derecho_cedido' servicios/*/src/main
  echo
  echo "# Permisos de base de los roles que leen esquemas ajenos"
  echo "\$ grep -nE 'ON (ALL TABLES IN SCHEMA )?(nucleo_financiero|organizador)\\b.*TO svc_(erp|publicidad|cumplimiento)' sql/00_base/*.sql ; echo exit=\$?"
  grep -nE 'ON (ALL TABLES IN SCHEMA )?(nucleo_financiero|organizador)\b.*TO svc_(erp|publicidad|cumplimiento)' sql/00_base/*.sql; echo "exit=$? (1 = ningun GRANT)"
} > "$OUT"
exit 0
