#!/bin/bash
# boveda.sh PUNTA : corre en local el trabajo "La boveda y el esquema no divergen" (atrapa eventos sin oyente, etc.)
S=${F1:?carpeta de trabajo}; cd ${REPO:?ruta del repositorio}; git worktree remove --force $S/bov 2>/dev/null; git worktree add -q --detach $S/bov $1 || exit 9; cd $S/bov; python3 -I $REPO/docs/operacion/fusion/controles/boveda.py | grep -E 'ROJO|FALLA|VERDE'; cd /; git -C ${REPO:?ruta del repositorio} worktree remove --force $S/bov
