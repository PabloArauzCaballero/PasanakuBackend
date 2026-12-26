#!/bin/bash
# esq.sh PUNTA PARTIDA... : comparador de T1 (722055921), con datos y permisos
cd ${REPO:?ruta del repositorio}; S=${F1:?carpeta de trabajo}; W=$S/wt-esq; N=$(git rev-parse $1); shift
git worktree remove --force $W 2>/dev/null; git worktree add -q --detach $W $N || exit 9
git show 722055921:scripts/ci/esquema_sobre_base_existente.sh > $W/scripts/ci/esquema_sobre_base_existente.sh
export PGHOST=/var/tmp/f1pg PGPORT=55432 PGUSER=postgres; cd $W; r=0
for b in "$@"; do bash scripts/ci/esquema_sobre_base_existente.sh $(git rev-parse $b) > $S/esq.out 2>&1; c=$?; echo "$b salida=$c"; tail -4 $S/esq.out | cut -c1-300; [ $c = 0 ] || r=1; done
cd /; git -C ${REPO:?ruta del repositorio} worktree remove --force $W; exit $r
