#!/bin/bash
# fusion.sh PR SHA DEV_ESPERADO ARBOL_ESPERADO MENSAJE : comprueba y fusiona
R=repos/pabloarauzcaballero/pasanakubackend; cd ${REPO:?ruta del repositorio}
d=$(gh api $R/git/ref/heads/dev --jq .object.sha); [ $d = $3 ] || { echo "DEV MOVIDO $d"; exit 1; }
read h m dr b < <(gh api $R/pulls/$1 --jq '[.head.sha,.mergeable_state,(.draft|tostring),.base.ref]|join(" ")')
[ $h = $2 ] || { echo "PUNTA MOVIDA $h"; exit 1; }; [ "$b $dr" = "dev false" ] || { echo "base/borrador $b $dr"; exit 1; }
case $m in clean|unstable) ;; *) echo "estado $m"; exit 1;; esac
rojo=$(gh api "$R/commits/$2/check-runs?per_page=100" --jq '[.check_runs[]|select(.conclusion!="success" and .conclusion!="skipped")]|length'); [ $rojo = 0 ] || { echo "controles sin verde: $rojo"; exit 1; }
hil=$(gh api $R/pulls/$1/ccr/review_threads --jq '[.. | objects | select(has("isResolved")) | select(.isResolved==false)]|length'); [ "$hil" = 0 ] || { echo "hilos $hil"; exit 1; }
git fetch -q origin dev $2; a=$(git merge-tree --write-tree $3 $2 | head -1); [ $a = $4 ] || { echo "arbol previsto $a"; exit 1; }
t=$(gh api $R/pulls/$1 --jq .title); ref=$(gh api $R/pulls/$1 --jq .head.ref)
n=$(gh api -X PUT $R/pulls/$1/merge -f sha=$2 -f merge_method=merge -f commit_title="Merge pull request #$1 from PabloArauzCaballero/$ref" -f commit_message="$t

$5" --jq .sha) || exit 1
git fetch -q origin dev; echo "FUSIONADO #$1 -> $n arbol $(git rev-parse $n^{tree}) $([ $(git rev-parse $n^{tree}) = $4 ] && echo IGUAL || echo DISTINTO)"
echo "real $(date -u +%H:%M): FUSIONADO #$1 -> dev $n" >> ${F1:?carpeta de trabajo}/orden.md
