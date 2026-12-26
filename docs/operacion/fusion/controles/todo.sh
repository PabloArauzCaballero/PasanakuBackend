#!/bin/bash
# todo.sh PUNTA PARTIDA... : compila, alarmas, boveda y esquema
S=${F1:?carpeta de trabajo}; U=$1; shift; bash $REPO/docs/operacion/fusion/controles/compila.sh $U; bash $REPO/docs/operacion/fusion/controles/alarmas.sh $U; echo == boveda; bash $REPO/docs/operacion/fusion/controles/boveda.sh $U 2>&1 | tail -8; echo == esq; bash $REPO/docs/operacion/fusion/controles/esq.sh $U "$@" 2>&1 | grep -E '^OK|ERROR|DIFER|falla|FATAL'
