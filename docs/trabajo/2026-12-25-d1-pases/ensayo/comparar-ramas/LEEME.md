# Comparar todas las ramas contra una unión (condición 275)

Se corre en un repositorio aparte y sin checkout, `r.git`, que usa los objetos del principal (`objects/info/alternates` y `shallow`), con las ramas del 25 y 26/12 en `refs/b/`.

1. `enM.txt`: `git log --raw --no-abbrev --no-renames --format= -m --since=2026-12-20 <union>`, dejando blob y ruta por línea, ordenado y sin repetir. `M.txt`: el sha de la unión.
2. `python3 commits.py <union> > ../cmp.txt`: los commits con algún archivo que la unión nunca tuvo, y cuyo título tampoco está. Las ramas ya clasificadas en `que-quedo-afuera.py` solo se cuentan.
3. `python3 lineas.py lista > ../need.txt`, bajar esos blobs en bloque, y `python3 lineas.py` (ver 4): qué parte de las líneas agregadas está en la unión. Cerca de 100%: entró de otra forma. Cerca de 0%: quedó afuera, y hay que decir por qué.
4. `lineas.py` lee los archivos en bloque, y necesita un repositorio que no baje objetos solo: `git init --bare r2.git` con `r.git/objects` en `objects/info/alternates`, y `GIT_DIR=r2.git`. Al final dice cuántos no encontró. En el disco entran pocos MB: todo va en `/dev/shm`.
