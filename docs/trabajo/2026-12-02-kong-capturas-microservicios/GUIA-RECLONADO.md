# Guía de re-clonado tras la reescritura del historial (H1.S3.M5)

> **No uses esta guía todavía.** La reescritura (H1.S3.M1–M4) **no se ejecutó**: es una acción
> destructiva sobre algo compartido y espera el OK explícito de Pablo en el momento (PLAN, H1.S3).
> Esta guía es para el día en que el orquestador avise: «historial reescrito, re-cloná».
> La única parte que conviene hacer **antes** de ese aviso es la sección 1 (subir todo lo pendiente).

- Microtarea: H1.S3.M5 del [PLAN](./PLAN.md). Evidencia de cada comando: [evidencia/H1.S3.M5.txt](./evidencia/H1.S3.M5.txt)
  (sandbox sintético, git 2.43.0, Linux).
- Alcance: las **5 máquinas de Pablo** con un clon del monorepo. No toca el código ni los remotos.

## 0. Qué cambia y por qué hay que re-clonar

| Qué | Detalle |
|---|---|
| Qué se borra del historial | Las capturas de evidencia (clase `captura` de [inventario/binarios.tsv](./inventario/binarios.tsv): 5883 archivos), con `git filter-repo` (H1.S3.M3). Los goldens, los íconos y los assets **no** se tocan. |
| Dónde | En los **dos** remotos: `origin` = `https://github.com/PabloArauzCaballero/PasanakuBackend` y `frontend-mirror` = PasanakuFrontend (el espejo que el orquestador sincroniza con `git commit-tree`). Todas las ramas y tags, con force-push (H1.S3.M4). |
| Consecuencia | Cambian los SHA de casi todos los commits. Un clon viejo y el remoto nuevo ya no comparten historia. |
| El riesgo | **Un solo push desde un clon viejo vuelve a subir las capturas** y anula la reescritura. Por eso el clon viejo se deja con el push deshabilitado (sección 2.5) y nunca se reusa. |
| Tamaño | El pack actual pesa ~700 MB (`git count-objects -vH` → `size-pack: 696.19 MiB`, 2026-12-05). Que GitHub baje su tamaño depende además de los `refs/pull/*` (AMB-4, sección 8). |

### Lo que NO hay que hacer en un clon viejo

| Prohibido | Por qué (visto en el sandbox, evidencia §11 y §12) |
|---|---|
| `git push` (cualquier rama) | Re-sube las capturas y la historia vieja. |
| `git pull` | Mezcla la historia vieja con la nueva. En el sandbox git la rechazó con `fatal: refusing to merge unrelated histories`, pero si las dos historias comparten un commit raíz el merge sí se hace y la captura queda en la historia de la rama. |
| `git fetch` **antes** de exportar los parches | Mueve `origin/*` a la historia nueva y `--not --remotes` deja de servir para saber qué no estaba subido (sección 3.3). |
| `git push --force` o copiar la carpeta `.git` vieja a otra máquina | Lo mismo, a mayor escala. |

## 1. Antes de empezar: comprobá que no queda trabajo sin subir

Hacelo **en cada máquina y en cada clon** (algunas máquinas tienen más de uno, y `git worktree`
cuenta). Lo ideal es hacerlo **antes** de la reescritura y subir todo con un push normal: lo que
esté en el remoto se reescribe junto con el resto y no hay que rescatar nada.

En macOS y Linux abrí una terminal; en Windows abrí **Git Bash** (sección 6). Pegá:

```bash
cd ~/ruta/a/PasanakuBackend          # tu clon (ajustá la ruta)
git status --short --branch
git stash list
git for-each-ref --format='%(refname:short)	%(upstream:short)	%(upstream:track)' refs/heads
git for-each-ref --format='%(refname:short)	%(upstream)' refs/heads | awk -F'\t' '$2=="" {print $1}'
git log --branches --not --remotes --oneline --decorate
git worktree list
git status --short --ignored
git remote -v
git remote get-url frontend-mirror   # si responde "error: No such remote", este clon no usa el espejo
df -h .
```

Cómo se lee cada salida (ejemplos literales del sandbox):

| Comando | Señal de trabajo pendiente | Qué hacer |
|---|---|---|
| `git status --short --branch` | líneas ` M`, `A `, `??` | commit + push, o guardarlo en el respaldo (2.1) |
| `git stash list` | cualquier línea `stash@{N}: …` | aplicarlo y subirlo, o exportarlo (2.3) |
| primer `for-each-ref` | `[ahead N]` (p. ej. `rama-con-remoto	origin/rama-con-remoto	[ahead 1]`) | `git push` de esa rama |
| segundo `for-each-ref` | lista ramas **sin remoto** (p. ej. `rama-solo-local`) | `git push -u origin <rama>` si es trabajo vivo |
| `git log --branches --not --remotes` | lista de commits que **no están en ningún remoto** | es exactamente lo que se perdería: subirlo o exportarlo (2.3) |
| `git worktree list` | más de una línea | repetir esta sección dentro de cada worktree |
| `git status --short --ignored` | `!! .env`, `!! local.properties`, … | archivos ignorados que **no** viajan con git: copiar los que hagan falta (2.4) |
| `git remote -v` / `get-url` | — | **anotá la URL de `frontend-mirror`**: hace falta en la sección 3 |
| `df -h .` | poco espacio libre | el respaldo con bundle duplica ~700 MB; si no entra, usá solo el renombrado (2.5) |

**La máquina está lista para re-clonar** cuando `git log --branches --not --remotes` no imprime
nada, `git stash list` está vacío y `git status --short` no muestra cambios (o todo eso quedó
exportado en la sección 2).

## 2. Respaldo local de cada clon

Todo esto se hace en el **clon viejo** y **sin `git fetch` previo** después del aviso.

```bash
cd ~/ruta/a/PasanakuBackend
FECHA=$(date +%Y%m%d)
RESCATE="../rescate-PasanakuBackend-$FECHA"
mkdir -p "$RESCATE/ramas" "$RESCATE/stash"
```

### 2.1 Guardar los cambios sin commit en un stash

```bash
git stash push --include-untracked -m respaldo-antes-de-reclonar
git stash list
```

### 2.2 Bundle completo (respaldo restaurable de todas las refs, incluido `refs/stash`)

```bash
git bundle create "$RESCATE/respaldo.bundle" --all
git bundle verify "$RESCATE/respaldo.bundle"          # debe terminar con "... is okay"
git bundle list-heads "$RESCATE/respaldo.bundle" | grep -c refs/stash   # 1 si había stash
```

El bundle **contiene las capturas**: es un respaldo privado de esa máquina. No se sube a ningún
lado ni se comparte. Para restaurarlo (probado, evidencia §8):

```bash
git clone respaldo.bundle restaurado
git -C restaurado fsck --full
git -C restaurado fetch ../respaldo.bundle refs/stash:refs/rescate/stash   # recupera el stash
```

### 2.3 Exportar como parches los commits y los stash que no están en el remoto

```bash
# Un directorio por rama con sus commits sin subir (funciona con ramas con barra: claude/kong-x)
git for-each-ref --format="%(refname:short)" refs/heads | while read -r b; do
  n=$(git rev-list --count "$b" --not --remotes)
  echo "$b: $n commits sin subir"
  if [ "$n" -gt 0 ]; then git format-patch -q -o "$RESCATE/ramas/$b" "$b" --not --remotes; fi
done
find "$RESCATE/ramas" -name "*.patch" | sort

# Cada stash como parche, con los archivos sin trackear incluidos
n=$(git stash list | wc -l); i=0
while [ "$i" -lt "$n" ]; do
  git stash show -p --binary --include-untracked "stash@{$i}" > "$RESCATE/stash/stash-$i.patch"
  i=$((i+1))
done
ls "$RESCATE/stash"
```

- `git format-patch` **no exporta commits de merge**. Si una rama local tiene merges propios sin
  subir, rescatala desde el bundle (2.2) y rehacé el merge en el clon nuevo.
- Si `git stash show … --include-untracked` responde `unknown option`, tu git es viejo: actualizalo
  (sección 6) antes de seguir; el bundle igual guardó el stash.

### 2.4 Copiar los archivos ignorados que hagan falta

```bash
git ls-files --others --ignored --exclude-standard
```

Copiá a `$RESCATE` solo lo que no se regenera (por ejemplo `.env` o `local.properties`). Lo que
se regenera (`node_modules`, `build/`, `.dart_tool/`, `.gradle/`) se vuelve a instalar en el clon
nuevo. **Nunca** pegues el contenido de un `.env` en un chat, un ticket o un reporte.

### 2.5 Deshabilitar el push y apartar el clon viejo

```bash
git remote set-url --push origin DESHABILITADO-historial-reescrito
git remote set-url --push frontend-mirror DESHABILITADO-historial-reescrito   # solo si existe el remoto
git remote -v       # las líneas (push) deben decir DESHABILITADO-historial-reescrito
git push origin dev # control: debe fallar con "fatal: 'DESHABILITADO-historial-reescrito' does not appear to be a git repository"
cd ..
mv PasanakuBackend "PasanakuBackend.antes-reescritura-$FECHA"
```

Antes del `mv`, cerrá el IDE que tenga abierta la carpeta y pará el daemon de Gradle
(`./gradlew --stop`); si no, en Windows el renombrado falla por archivos bloqueados.

El clon viejo **no se borra** con esta guía: se conserva hasta que Pablo dé por cerrado H1.S3.

## 3. Re-clonado de los dos remotos

### 3.1 Clon nuevo

```bash
cd ~/ruta/padre            # la carpeta donde estaba el clon viejo
git clone https://github.com/PabloArauzCaballero/PasanakuBackend.git PasanakuBackend
cd PasanakuBackend
git remote add frontend-mirror <URL anotada en la sección 1>    # solo si el clon viejo lo tenía
git fetch frontend-mirror
git remote -v
git branch -a
```

Si usás SSH en vez de HTTPS, cloná con la misma URL que muestra `git remote get-url origin` en el
clon viejo.

### 3.2 Comprobación de que el clon es de la historia nueva

```bash
git ls-remote origin refs/heads/dev ; git rev-parse origin/dev            # los dos SHA iguales
git ls-remote frontend-mirror refs/heads/dev ; git rev-parse frontend-mirror/dev
git rev-parse 'origin/dev^{tree}' 'frontend-mirror/dev^{tree}'            # informativo: iguales si el espejo está sincronizado
```

### 3.3 Si ya hiciste `git fetch` en el clon viejo después de la reescritura

En el sandbox, tras el fetch, `git rev-list --count rama-solo-local --not --remotes` pasó de 3 a 4
porque se coló un commit viejo ya subido (evidencia §11). Usá el reflog de la rama remota para
volver a la posición anterior al fetch:

```bash
git log -g --format='%h %gs' -2 origin/dev        # la línea "fetch origin: forced-update" es la nueva
git rev-list --count <rama> --not 'origin/dev@{1}'
git format-patch -o "$RESCATE/ramas/<rama>" <rama> --not 'origin/dev@{1}'
```

Si la rama salió de otra rama remota, reemplazá `origin/dev` por esa. Si hay dudas, rescatá
desde el bundle (2.2), que guardó las refs remotas de antes.

## 4. Rescate de ramas locales y stash en el clon nuevo

### 4.1 Ramas

```bash
cd ~/ruta/padre/PasanakuBackend
RESCATE="../rescate-PasanakuBackend-<FECHA>"

# ¿Algún parche trae capturas? Esos archivos NO deben volver al repo.
grep -l 'evidencia/.*\.png' "$RESCATE"/ramas/*/*.patch "$RESCATE"/ramas/*/*/*.patch 2>/dev/null

# Rama que existía en el remoto: partir de su versión reescrita
git switch -c <rama> origin/<rama>
# Rama que solo era local: partir de la rama de la que salió (normalmente dev)
git switch -c <rama> origin/dev

git am --3way --exclude='docs/trabajo/*/evidencia/*.png' "$RESCATE/ramas/<rama>"/*.patch
git log --oneline -5
```

- `--exclude` deja afuera las capturas de los parches. Si un commit **solo** traía capturas,
  queda vacío; se elimina con `git rebase --no-keep-empty --force-rebase origin/dev` (probado en
  el sandbox: «local 3 agrega captura» desapareció y quedaron «local 1» y «local 2»). Las
  capturas nuevas van como artifact de CI, no al repo (decisión de Pablo del 2026-12-02).
- Si `git am` se detiene con `CONFLICT`: resolvé el archivo, `git add <archivo>` y
  `git am --continue`; o `git am --abort` para volver a como estaba la rama (probado, evidencia §6).
- Después, `git push -u origin <rama>` con un push **normal** (nunca `--force`).

### 4.2 Stash

Aplicalos del más viejo (número más alto) al más nuevo, guardando cada uno como stash nuevo:

```bash
git switch dev
git apply --3way "$RESCATE/stash/stash-1.patch"
git status --short                                   # quedan en el índice (columna izquierda)
git stash push --include-untracked -m 'rescatado: stash-1'
git apply --3way "$RESCATE/stash/stash-0.patch"
git stash push --include-untracked -m 'rescatado: stash-0'
git stash list
```

`stash-0.patch` es el `respaldo-antes-de-reclonar` de la sección 2.1.

### 4.3 Archivos ignorados

```bash
cp "$RESCATE/.env" .          # o el archivo que corresponda
git check-ignore -v .env      # debe mostrar la regla de .gitignore que lo ignora
```

## 5. Verificación final (en el clon nuevo)

Antes de borrar nada del clon viejo, anotá ahí **un blob de captura de muestra** para comprobar
que el clon nuevo ya no lo tiene. Tomá cualquier ruta de clase `captura` de `binarios.tsv`:

```bash
# En el clon VIEJO
RUTA='docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/h10-s2-m1-login-deeplink-2026-10-14.png'
C=$(git log --all --format=%H --diff-filter=A -1 -- "$RUTA"); git rev-parse "$C:$RUTA"   # anotá el SHA
```

```bash
# En el clon NUEVO
git log --oneline -3 origin/dev
git fsck --full                                                     # exit 0; "dangling …" no es error
git count-objects -vH                                               # size-pack menor que el del clon viejo
git log --all --oneline -- 'docs/trabajo/*/evidencia/*.png'         # vacío
git rev-list --objects --all | grep -cE '/evidencia/[^/]*\.png$'    # 0 (grep sale con código 1 cuando cuenta 0)
git cat-file -e <SHA del blob anotado>; echo $?                     # distinto de 0: el blob no está
git ls-remote origin refs/heads/dev ; git rev-parse origin/dev      # iguales
```

Control cruzado: el mismo `git cat-file -e <SHA>` en el clon **viejo** sale con 0. Si en el
nuevo también sale con 0, el clon no es de la historia reescrita: pará y avisá al orquestador.

La lista de patrones exacta que se removió la fija H1.S3.M3; si difiere del glob de arriba, usá
la de su evidencia.

## 6. macOS y Windows

### macOS

- La terminal por defecto es zsh. Los bloques de esta guía se probaron en bash: escribí `bash`
  antes de pegarlos (macOS trae `/bin/bash`). En zsh, un glob sin coincidencias (`*.patch`) corta
  el comando con `no matches found`.
- `git --version`: si alguna opción de la guía responde `unknown option`, instalá un git más
  nuevo (por ejemplo con Homebrew, `brew install git`) y abrí una terminal nueva.
- El disco de la Mac ya se llenó en este trabajo (REPORTE, 04-dic). Mirá `df -h .` antes del
  bundle; si quedan menos de ~2 GB libres, saltá el bundle y quedate con el renombrado (2.5).
- Cerrá Android Studio, IntelliJ, Xcode y VS Code sobre la carpeta antes del `mv`; si Docker
  Desktop tiene contenedores con volúmenes montados desde el clon, bajalos antes.

### Windows

- Usá **Git Bash** (viene con Git for Windows): los bloques de esta guía corren igual. PowerShell
  **no** se probó en esta sesión.
- Rutas largas: hay rutas versionadas de 207 caracteres (`git ls-files | awk '{print length}' | sort -n | tail -1`),
  que con `C:\Users\<usuario>\…` pasan el límite clásico de 260. Git for Windows trae la opción
  `core.longpaths` para eso: `git config --global core.longpaths true` antes de clonar.
  **No probado en esta sesión** (es propia de Git for Windows; el sandbox fue Linux).
- Fin de línea: un clon recién hecho puede mostrar `gradlew.bat` como modificado (pasó en esta
  sesión y está anotado en el relevo del 2026-12-04). Es ruido de `.gitattributes`
  (`gradlew.bat text eol=crlf`); se limpia con `git checkout -- gradlew.bat` y **no** se commitea.
- Si el `mv` falla, lo habitual es un proceso con la carpeta abierta: IDE, daemon de Gradle
  (`./gradlew --stop`), Docker Desktop, el antivirus o una terminal parada adentro. (No reproducido
  en esta sesión: el sandbox fue Linux.)
- Si el clon vive dentro de WSL, seguí los pasos de macOS/Linux dentro de WSL.

## 7. Lista de chequeo por máquina

Pablo completa el nombre de cada máquina (esta guía no los conoce; el relevo solo nombra la Mac
del orquestador). Una columna por máquina; marcá `x` al cerrar cada paso.

| Paso | Máq. 1 (Mac orquestador) | Máq. 2 | Máq. 3 | Máq. 4 | Máq. 5 |
|---|---|---|---|---|---|
| Nombre / SO / ruta del clon | | | | | |
| 1 · `git log --branches --not --remotes` revisado (y por worktree) | | | | | |
| 1 · `git stash list` revisado | | | | | |
| 1 · URL de `frontend-mirror` anotada (o «no tiene») | | | | | |
| 1 · Todo lo vivo subido con push normal **antes** de la reescritura | | | | | |
| 2.1 · `stash push --include-untracked` | | | | | |
| 2.2 · `bundle verify` → «is okay» (o saltado por disco) | | | | | |
| 2.3 · parches de ramas y stash en `$RESCATE` | | | | | |
| 2.4 · ignorados necesarios copiados | | | | | |
| 5 · SHA de blob de muestra anotado (en el viejo) | | | | | |
| 2.5 · push deshabilitado + `git push` de control falla | | | | | |
| 2.5 · clon viejo renombrado | | | | | |
| 3 · clon nuevo + `frontend-mirror` agregado | | | | | |
| 3.2 · `ls-remote` = `rev-parse` en los dos remotos | | | | | |
| 4 · ramas rescatadas con `am` y subidas con push normal | | | | | |
| 4 · stash re-aplicados | | | | | |
| 5 · `fsck --full` exit 0 | | | | | |
| 5 · `log --all -- '<capturas>'` vacío y `cat-file -e` ≠ 0 | | | | | |
| Dependencias reinstaladas y build local como antes | | | | | |

## 8. Pedido a GitHub Support por `refs/pull/*` (AMB-4) — borrador, **no enviado**

GitHub mantiene los objetos referenciados por las refs de los pull requests (`refs/pull/*`), que
no se pueden reescribir con force-push. Hasta que Support haga su limpieza, las capturas pueden
seguir ocupando espacio en el remoto. Abrir el ticket es una acción hacia afuera con la cuenta de
Pablo: **lo abre Pablo**, después de H1.S3.M4, desde la página de soporte de GitHub. Borrador:

> Asunto: Remove cached objects after history rewrite — PabloArauzCaballero/PasanakuBackend
> (y PabloArauzCaballero/PasanakuFrontend)
>
> We rewrote the history of these repositories with git filter-repo to remove binary screenshots
> (no secrets involved) and force-pushed all branches and tags on <fecha>. Old objects are still
> referenced by pull request refs. Could you please run a garbage collection / remove the cached
> views and dereferenced objects so the repository size reflects the rewritten history?
> Example removed path: docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/h10-s2-m1-login-deeplink-2026-10-14.png

Antes de enviarlo, confirmá el nombre exacto del repo espejo con `git remote get-url frontend-mirror`.
El número de ticket va al PLAN (DoD de H1.S3.M5), y lo anota el orquestador.
