# uso: unir.sh <commit de dev en verde>. Crea la rama de pase en una carpeta nueva; no sube nada.
set -e; aca=$(dirname "$(readlink -f "$0")")
cd /home/user/PasanakuBackend; P=$1; W=$(mktemp -d /dev/shm/unionXXXX)/r; echo $W > /dev/shm/union-dir
git worktree add -q -b claude/d1-pase-test-20261227 $W $P; cd $W
git merge --no-commit --no-ff origin/test >/dev/null 2>&1 || true
git diff --name-only --diff-filter=U | sort > /dev/shm/ch-ahora.txt
diff "$aca/choques-esperados.txt" /dev/shm/ch-ahora.txt && echo "chocan los 18 esperados"
xargs git checkout -q --ours -- < /dev/shm/ch-ahora.txt; git add -A
echo "fuera de docs, distinto de $P: $(git diff --cached --name-only $P -- . ':!docs' | wc -l)"; echo "documentos que suma test: $(git diff --cached --name-only $P -- docs | wc -l)"
