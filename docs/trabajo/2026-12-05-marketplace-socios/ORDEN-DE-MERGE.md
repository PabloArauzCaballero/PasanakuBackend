# Orden de merge del marketplace y mapa de choques

> **Resumen: si se sigue el orden de §4, se resuelven conflictos en 3 pasos: #619 (14 archivos), #642 (2) y #622 (2).
> Todos los demás PRs entran limpios. Hay un bloqueo que no es de merge: #641, #636 y #639 rompen
> `generar_compose.py` en su propio head, y su CI nunca corrió (§3.1).**

- Fecha: 2026-12-05 · Autor: sesión de **analista de integración**. Solo leí las ramas de los PRs; no empujé a ninguna y no toqué código de producto.
- `origin/dev` analizado: **`8a2643b8bf`** (merge de #609; #613, la orquestadora de la Ola 1, ya está en dev).
- **Las ramas siguen cambiando.** Todo lo de abajo vale para los SHAs de la tabla §1. Hice un segundo `git fetch` justo antes
  de escribir este documento y ningún head había cambiado. Si un head cambia, repetí el comando de §6.
- Peldaño de evidencia (regla 30): **merge simulado y verificadores observados** en un worktree descartable. No se mergeó nada
  a dev ni se ejecutó la CI real. Lo que quedó sin ejercitar está en §7.

## 1. Estado de cada PR contra `origin/dev`

`merge-tree` = `git merge-tree --write-tree --name-only origin/dev <head>`. `GitHub` = `mergeable_state` de la API.
`CI` = la última corrida de Actions sobre ese head.

| PR | Ola · lote | Rama | Head analizado | Base | Detrás de dev | merge-tree vs dev | GitHub | CI del head |
|---|---|---|---|---|---|---|---|---|
| #616 | 1 · L1 tienda | `claude/mkt-ola1-L1-tienda` | `4938b1a022` | dev | 0 | limpio | clean | verde |
| #630 | 1 · L2 reseñas | `claude/mkt-ola1-L2-resenas` | `5cdeebc4a0` | dev | 0 | limpio | clean | verde |
| #618 | 1 · L3 app | `claude/mkt-ola1-L3-app` | `ab6bc1685e` | dev | 0 | limpio | unstable | CI rojo: *Release iOS · deep link (simulador)* |
| #614 | 1 · íconos 3D | `claude/mkt-iconos-3d` | `bab5e5d65d` | dev | 124 | limpio | unstable | CI rojo: *Detectar impacto · Sin capturas nuevas en el repo* |
| #622 | 1 · semilla categorías (draft) | `claude/mkt-semilla-categorias` | `e03c7d2587` | dev | 122 | limpio | clean | sin corridas |
| #620 | 2 · orquestadora | `claude/marketplace-ola2-plan` | `8a6e8ab2eb` | dev | 0 | limpio | unstable | Bóveda verde · CI en curso |
| #641 | 2 · L1 socios | `claude/mkt-ola2-L1-socios` | `4b0f0fc800` | dev | 125 | **23 archivos** (\*) | dirty | **sin corridas** |
| #636 | 2 · L2 billetera | `claude/mkt-ola2-L2-billetera` | `862569e4b5` | dev | 125 | **23 archivos** (\*) | dirty | **sin corridas** |
| #639 | 2 · L3 cumplimiento/backoffice | `claude/mkt-ola2-L3-identidad-cumplimiento-backoffice` | `7239714705` | dev | 125 | **23 archivos** (\*) | dirty | **sin corridas** |
| #637 | 2 · L4 portal | `claude/mkt-ola2-L4-portal-socios` | `2b63f55e62` | dev | 125 | **23 archivos** (\*) | dirty | **sin corridas** |
| #619 | 3 · orquestadora | `claude/marketplace-ola3-plan` | `a885242481` | dev | 0 | limpio | clean | verde |
| #638 | 3 · L1 conversaciones | `claude/mkt-ola3-L1-conversaciones` | `40cbca4b14` | dev | 31 | **10 archivos** (\*\*) | dirty | sin corridas |
| #642 | 3 · L2 tiempo real | `claude/mkt-ola3-L2-tiempo-real` | `8b950a651b` | dev | 15 | limpio | unstable | **rojo**: `verificar_seguridad.py` (docs/Seguridad.md) y análisis estático |
| #640 | 3 · L3 app | `claude/mkt-ola3-L3-app` | `b2e8497e63` | dev | 31 | **10 archivos** (\*\*) | dirty | sin corridas |
| #633 | 3 · L4 bandeja | `claude/mkt-ola3-L4-portal` | `a52f1c9fe6` | dev | 31 | **10 archivos** (\*\*) | dirty | verde en `c1bf647`; el head actual no tiene corridas |

(\*) **Los 4 lotes de la Ola 2 chocan hoy con dev por el mismo motivo.** Se ramificaron de un commit viejo de su orquestadora
(`dac2ad16b9`). Desde ese commit, #620 avanzó 146 commits: R0, R1 y el merge de dev. Los 23 archivos son los mismos en los
cuatro lotes: README, `docs/Restricciones.md`, `docs/catalogo-de-datos.md`, seis planes, `infra/seeders/minimos/manifiesto.json`,
postman de identidad y publicidad, `scripts/metadata_enriquecida.json`, `scripts/modelo.py`, `catalogo-datos.json`,
`identidad.yaml`, `publicidad.yaml`, el cliente Dart de publicidad, `nulabilidad.sql`, `restricciones.sql` y `sembrar.sql`.
**Sobre `dev + #620` los cuatro entran limpios.** Probé cada uno con `git merge-tree` contra el merge simulado `dev + #620`
y ninguno dio conflicto.

(\*\*) Lo mismo pasa con #638, #640 y #633 respecto de #619: se ramificaron en `03e2c98cc5`, un commit de #619.
Los 10 archivos son README, `docs/catalogo-de-datos.md`, seis planes, `metadata_enriquecida.json` y `catalogo-datos.json`.
**Sobre `dev + #619` los cuatro lotes de la Ola 3 entran limpios.**

**Consecuencia práctica:** GitHub no corre los workflows `pull_request` de un PR en estado `dirty`. Por eso 7 lotes no tienen CI
sobre su head. Tampoco se dispara sola después de mergear la orquestadora: cada lote tiene que hacer `git merge origin/dev` y
empujar para que su CI corra (§4).

## 2. Pares de PRs que tocan los mismos archivos

"Propios" = archivos que el PR cambia **sobre su base lógica**: dev para la Ola 1 y las orquestadoras, `dev + su orquestadora`
para los lotes. Calculé el diff entre la base y el merge simulado. Cada par se clasifica en generado o escrito a mano.

| Par | Archivos en común | Choque textual | Tipo | Resolución |
|---|---|---|---|---|
| **#620 ↔ #619** (orquestadoras) | 34 | **Sí, 14** (§5 paso 6) | 4 generados + 10 escritos a mano (cifras e índices) | Generados: regenerar. A mano: unir las dos versiones y corregir cifras |
| #620 ↔ #642 | `kong.yml`, `kong.test.yml`, `kong.desplegado.yml`, `humo-kong`, `manifiesto.json`, `sembrar.sql` | **Sí, 2**: `manifiesto.json` y `sembrar.sql` | `manifiesto.json` se edita a mano (es la entrada del generador); `sembrar.sql` es generado | Unir la lista `orden` y correr `generar_semillas.py`. Kong entra limpio, pero se regenera igual |
| #620 ↔ #622 · #642 ↔ #622 | `manifiesto.json`, `sembrar.sql` | **Sí, 2** cuando #622 entra después de #620 y #642 | igual que el anterior | igual |
| #619 ↔ #642 | Kong (3) + `humo-kong`, `sembrar.sql`, `RutasDeTiempoReal.java`, `EsqueletoDeTiempoRealWebTest.java` | No: el lote ya trae los commits de #619 | Java escrito a mano, pero es el esqueleto 501 que el lote reemplaza | Ninguna |
| #619 ↔ #638 | `docker-compose.coolify.yml`, 4 `Rutas*.java`, 4 `application*.yml` de conversaciones, `EsqueletoWebTest` | No, por la misma razón | a mano (esqueleto) | Ninguna |
| #620 ↔ #641 / #636 / #639 | controladores esqueleto (`SociosController`, `BilleterasDeSocioController`, `CribadosController`, `UsuariosDeSocioController`) y sus WebTest, `application.yml` de nucleo-financiero | No: el R0 de #620 los tocó después y git los combina | a mano | Ninguna, pero la revisión del lote tiene que mirar que el R0 de #620 no se pierda en el combinado |
| #620 ↔ #638 · #620 ↔ #619 | `docker-compose.coolify.yml` | No | generado (`generar_compose.py --coolify`) | Regenerar |
| #637 ↔ #633 | `yarn.lock` | No | generado por yarn | `yarn install` (§5, yarn.lock) |
| #619 ↔ #641 | `sql/61_dev/sembrar_dev.sql` | No | generado (`generar_semillas.py`) | Ninguna |
| #616 ↔ #619 | `despliegue/ensayos/catalogo_aliados_test.sh` | No | a mano | Ninguna |
| Ola 1 entre sí (#616, #630, #618, #614, #622) | ninguno | No | — | — |

## 3. Revisión de los puntos pedidos

### 3.1 Bloqueante (no es de merge): `generar_compose.py` falla con #641, #636 y #639

Corrí `python3 scripts/generar_compose.py` en el head de #641 y sobre `dev + #620 + lote` para cada lote. Sale con EXIT=1 en
los tres casos, con este mensaje: *"Variables que ningun valor cubre; agregalas al script antes de generar"*:

- **#641**: `publicidad: SOCIOS_KYB_DOCUMENTOS_OBLIGATORIOS`, `SOCIOS_KYB_NIVEL_KYC_MINIMO`, `SOCIOS_URL_IMAGENES`
- **#636**: `nucleo-financiero: NUCLEO_FINANCIERO_SERVICIO_CLAVE`, `…_SERVICIO_TELEFONO`, `…_SERVICIO_TOKEN`, `…_SERVICIO_TOTP_SEMILLA`
- **#639**: `cumplimiento: CRIBADO_DOBLE_DISPONIBLE`, `CRIBADO_DOBLE_REGISTROS`

El paso *6h* de `ci.yml` corre `generar_compose.py --coolify`, así que la CI de los tres va a ponerse **roja** apenas corra.
Hoy no corre porque los PRs están `dirty` (§1). El arreglo le corresponde a cada lote: registrar la variable en
`scripts/generar_compose.py` con su valor por entorno. Ese arreglo no lo hice; no es mi alcance.
#637 y los cuatro lotes de la Ola 3 regeneran compose sin fallas.

### 3.2 Numeración de CU, ADR y restricciones: sin colisión

- **CU**: #620 trae CU-143…CU-150 (CU-150 = analítica del socio). #619 **ya renumeró** la Ola 3 a CU-151…CU-158. `git grep CU-150`
  fuera de `docs/trabajo/` en #619 y sus cuatro lotes da **0 archivos**. Solo quedan menciones históricas en
  `docs/trabajo/…/OLA-3/` (PLAN, REPORTE y evidencia de la renumeración), que no son contrato.
- **ADR**: dev llega hasta 064. #620 agrega 065, #619 agrega 070 y 071. No se pisan.
- **Restricciones**: #620 agrega R-BIL-34/35, R-PUB-12/13/14 y R-UIF-14. #619 agrega R-CHT-01…07. No se pisan.
- **Semillas numeradas** en `sql/60_semillas`: 27 (#622), 28 (#620) y 31 (#642), sin repetidos. En `sql/61_dev`: 21 (#616) y 28 (#641).

### 3.3 Esquema y migraciones

Solo #620 y #619 tocan el modelo: `scripts/modelo.py`, `docs/entidades/*.puml`, `docs/Restricciones.md` y el DDL generado.
Ningún lote cambia el modelo. Sobre `dev + Ola 1 + #620 + #619` (con los generados regenerados), `generar_ddl.py` deja
`git diff --exit-code -- sql/` **sin diff**, `verificar_criterios.py` y `verificar_carriles.py` dan EXIT=0, y
`generar_gateway.py --verificar` también da EXIT=0.

### 3.4 Contratos (`publicidad.yaml` y otros)

`servicios/publicidad/.../publicidad.yaml`, `identidad.yaml`, el cliente Dart de publicidad y las colecciones de postman solo
cambian en #620. Los lotes de la Ola 2 los muestran en conflicto contra dev únicamente por la base vieja (§1 \*).
Ningún PR de la Ola 1 ni de la Ola 3 toca `publicidad.yaml`. Los clientes `clientes/*/…` se generan con
`./gradlew generarClientes`; de lo versionado solo cambia `clientes/dart/publicidad/lib/aportaya_cliente_publicidad.dart`,
y solo en #620.

### 3.5 `apps/portal-socios` (#637) y la bandeja (#633)

#633 **no toca** `apps/portal-socios/`. Crea la librería `packages/chat-socios/` y la verifica contra un doble declarado
(lo dice su cuerpo: "montaje en `apps/portal-socios` (línea exacta para la Ola 2 en el REPORTE)"). No hay choque de archivos.
Hay una dependencia de integración: alguien tiene que montar `@aportaya/chat-socios` dentro del portal **después** de
#637 y #633. Ese trabajo no está en ninguno de los dos PRs. Comparten `yarn.lock`, `package.json` raíz y `tsconfig.base.json`;
git los combina sin conflicto (#633 agrega el workspace `packages/chat-socios`, #637 agrega `apps/portal-socios`).

### 3.6 `kong.yml`, Gradle, `pubspec.lock`, `yarn.lock`

- **Kong** (`despliegue/kong/kong*.yml`, `postman/kong/humo-kong…`): lo generan #620, #619 y #642 con `scripts/generar_gateway.py`.
  Solo `humo-kong` choca textualmente, en #619. Después de cada uno de esos merges hay que regenerar y verificar
  (`generar_gateway.py --verificar` EXIT=0 en la simulación).
- **Gradle**: `settings.gradle.kts` hace un barrido de `servicios/` y ningún PR lo toca. `gradle/libs.versions.toml` solo
  cambia en #619. `gradle.lockfile`: `servicios/conversaciones` (#619) y `servicios/publicidad` (#641), sin solapamiento.
- **pubspec**: `apps/movil/pubspec.{yaml,lock}` solo en #640 y `packages/diseno_flutter/pubspec.yaml` solo en #614.
  #618 y #640 (las dos de la app) no comparten ningún archivo.
- **yarn.lock**: #637 y #633 (§3.5).

### 3.7 README y cifras que verifica `verificar_boveda.py`

README cambia en #614, #619, #620, #622 y #637, pero solo choca textualmente en #619. **El choque de verdad es semántico.**
Con #620 y #619 juntos, las cifras vigentes según `verificar_boveda.py` son:

> **137 casos de uso · 393 tablas · 355 entidades · 224 restricciones · 65 ADR**

Cada orquestadora dice lo suyo: #620 dice 129 CU, 381 tablas, 217 restricciones y 63 ADR; #619 dice 129, 387, 218 y 64.
Hay además **archivos que git combina sin conflicto pero que quedan mal**:

- `docs/CasosDeUso/_CasosDeUso.md`: el frontmatter `total_casos` tiene que decir 137.
- `docs/planes/00c Recetario · implementar un caso de uso.md`, `17 Plan de acción secuencial…` y `docs/planes/informe.md`:
  dicen 129 casos de uso y tienen que decir 137.
- `docs/Arquitectura/_Arquitectura.md`: hay que dejar **las tres filas** (065, 070 y 071). Si se toma un solo lado,
  `verificar_boveda` falla con *"toda decisión está en el índice"*.
- `docs/Seguridad.md`: tiene que decir 224 restricciones. Si no, `verificar_seguridad.py` falla.

## 4. Orden de merge recomendado

Cada orquestadora va antes que sus lotes. Las dos orquestadoras van una detrás de la otra. Después, los lotes de la Ola 2 y
de la Ola 3 pueden entrar **en cualquier orden** entre sí; probé dos órdenes distintos y el resultado fue el mismo
(§6, órdenes C y C2).

| Paso | PR | Choca al llegar | Quién resuelve | Condición previa además de la revisión |
|---|---|---|---|---|
| 1 | #616 Ola 1 · L1 | no | — | — |
| 2 | #630 Ola 1 · L2 | no | — | — |
| 3 | #618 Ola 1 · L3 | no | — | CI: decidir el rojo de *Release iOS · deep link* |
| 4 | #614 íconos 3D | no | — | CI: decidir el rojo de *Sin capturas nuevas* |
| 5 | **#620 orquestadora Ola 2** | no | — | CI del head en verde (estaba corriendo) |
| 6 | **#619 orquestadora Ola 3** | **sí, 14 archivos** | la sesión de #619, en su rama, después de 5 | §5 paso 6 |
| 7 | #641, #636, #639, #637 (Ola 2) | no | — | `merge origin/dev` + push para que corra la CI; #641, #636 y #639 arreglan antes §3.1 |
| 8 | #638, #640, #633 (Ola 3) | no | — | `merge origin/dev` + push para que corra la CI |
| 9 | #642 Ola 3 · L2 | **sí, 2** (`manifiesto.json`, `sembrar.sql`) | la sesión de #642 | §5 paso 9; además, su CI roja actual |
| 10 | #622 semilla de categorías (draft) | **sí, 2** (los mismos) | la sesión de #622 | OK de negocio (D7) y salir de draft |
| 11 | integración `chat-socios` en `apps/portal-socios` | — | trabajo nuevo, sin dueño | §3.5 |

**Por qué este orden.**

- **Ola 1 primero.** Está al día con dev, son PRs chicos y no chocan con nadie.
- **#620 antes que #619.** La numeración ya se decidió así: la Ola 3 renumeró a CU-151 para dejarle CU-143…150 a la Ola 2.
  El costo es el mismo en los dos sentidos: con #619 primero, #620 chocaba en 16 archivos (orden B). Con #620 primero, el
  conflicto de cifras se resuelve una sola vez, en la rama que conoce las últimas cifras.
- **#642 y #622 al final de su grupo.** Los dos agregan una línea a `manifiesto.json`. El que llega después regenera
  `sembrar.sql`. Si alguno de los dos entra antes, el otro absorbe la resolución; en total es una resolución de 2 archivos
  por cada uno que llega tarde.

**Alternativa si #620 se demora.** Se puede invertir: #619 y sus lotes primero, después #620 con los suyos (orden B,
simulado). En ese caso, #620 resuelve 16 archivos (los 14 de antes más `manifiesto.json` y `sembrar.sql`) y #642 entra limpio.

## 5. Comandos para resolver en cada paso con choque

Todo se corre desde la raíz del clon, **en la rama del PR**, nunca en dev. El bloque `REGENERAR` lo validé en el head de #620:
deja **0 archivos cambiados** (reproduce exactamente lo versionado). También dejó 0 cambios sobre `dev + cada PR limpio`.

```bash
# REGENERAR: todos los generados, en este orden
python3 scripts/generar_ddl.py
python3 scripts/generar_semillas.py
python3 scripts/inyectar_metadata.py
python3 -I scripts/catalogo_de_datos.py --escribir
python3 scripts/generar_gateway.py
python3 scripts/generar_compose.py && python3 scripts/generar_compose.py --coolify
python3 scripts/generar_postman.py
python3 scripts/generar_catalogo_operaciones.py
# clientes (solo si cambió un OpenAPI):  ./gradlew generarClientes
```

> ⚠️ **No corras `scripts/generar_boveda.py`.** Sobre `origin/dev` limpio cambia 102 archivos de `docs/Modelos/`
> y rompe wikilinks. No forma parte de la regeneración vigente.

### Paso 6 — #619 después de que #620 esté en dev

```bash
git fetch origin && git switch claude/marketplace-ola3-plan && git merge origin/dev
# 1) Generados: tomá cualquiera de los dos lados y regenerá
git checkout --theirs -- docs/catalogo-de-datos.md scripts/metadata_enriquecida.json \
  servicios/auditoria/src/main/resources/catalogo/catalogo-datos.json \
  postman/kong/humo-kong.postman_collection.json
#    → bloque REGENERAR
# 2) Índice de ADR: dejá las TRES filas (065 de la Ola 2, 070 y 071 de la Ola 3)
#    docs/Arquitectura/_Arquitectura.md
# 3) Cifras escritas a mano: README.md, docs/Seguridad.md, docs/planes/00, 01, 02, 05, 06, 07 y 18
#    → resolver con las cifras que imprime verificar_boveda ("cifras vigentes"); con los heads de hoy:
#      137 casos de uso · 393 tablas · 355 entidades · 224 restricciones · 65 ADR
# 4) Archivos que git combina sin conflicto pero quedan desfasados:
#    docs/CasosDeUso/_CasosDeUso.md (total_casos: 137), docs/planes/00c…, 17…, informe.md
python3 scripts/verificar_boveda.py      # tiene que dar TODO OK
python3 scripts/verificar_seguridad.py   # docs/Seguridad.md con 224 restricciones
python3 scripts/verificar_criterios.py
python3 scripts/generar_gateway.py --verificar
python3 scripts/generar_ddl.py && git diff --exit-code -- sql/
git checkout -- gradlew.bat 2>/dev/null; git add -A && git commit   # sin --force al empujar
```

### Paso 7 / 8 — cada lote, después de su orquestadora

```bash
git fetch origin && git switch <rama-del-lote> && git merge origin/dev   # tiene que entrar limpio
#   → bloque REGENERAR; tiene que dejar 0 cambios (y en #641/#636/#639, generar_compose sin fallas)
git push            # para que corra su CI, que hoy no corre por estado dirty
```

### Paso 9 / 10 — #642 y #622 (`manifiesto.json`)

```bash
git fetch origin && git switch <rama> && git merge origin/dev
# manifiesto.json se edita a mano (es la ENTRADA de generar_semillas). Unir la lista "orden":
#   … "26-politica-medida-cuenta.json", "27-categorias-comerciales.json",
#     "28-terminos-sentimiento.json", "31-plantillas-del-chat.json"
#   (cada una solo si su archivo existe en ese momento)
git checkout --theirs -- sql/60_semillas/sembrar.sql
#   → bloque REGENERAR (generar_semillas reescribe sembrar.sql desde el manifiesto)
python3 scripts/verificar_boveda.py
```

### `yarn.lock` — después de #637 y #633

No hay choque textual. Después de mergear el segundo de los dos, en cualquier rama que los tenga a ambos:
`yarn install` seguido de `yarn install --immutable`. Si el lockfile cambia, se commitea en esa rama.

## 6. Cómo lo verifiqué (reproducible)

1. `git fetch origin` y fetch de cada rama por nombre. Los SHAs de §1 son los de ese fetch; el re-fetch previo a escribir
   no mostró cambios.
2. Por PR: `git merge-tree --write-tree --name-only --no-messages origin/dev <head>`. Los resultados están en la tabla §1.
3. Archivos propios: base lógica más el merge simulado con `git commit-tree`, seguido de `git diff --name-only`. Con eso se
   calculó la intersección de los 105 pares, que da la tabla §2.
4. **Merges secuenciales reales** en un worktree descartable, sobre `origin/dev`:
   - Orden **A**: Ola 1, #620, lotes de la Ola 2, #619, lotes de la Ola 3, #622. Chocan #619 (14), #642 (2) y #622 (2).
   - Orden **B**: Ola 1, #619, lotes de la Ola 3, #620, lotes de la Ola 2, #622. Chocan #620 (16) y #622 (2).
   - Orden **C** (el recomendado): Ola 1, #620, #619, lotes de la Ola 2, lotes de la Ola 3, #622. Chocan #619 (14),
     #642 (2) y #622 (2).
   - Orden **C2**: igual que C, con los lotes de las dos olas intercalados. Los choques fueron los mismos.
5. Después de cada paso: bloque REGENERAR, `verificar_boveda.py` y `generar_gateway.py --verificar`. Sobre el estado
   `dev + Ola 1 + #620 + #619`, con los 4 generados regenerados, los únicos fallos que quedan son los a mano de §3.7.
   `verificar_seguridad.py` falla solo por la cifra de `docs/Seguridad.md`.
6. CI y `mergeable_state`: `gh api repos/…/pulls/<n>` y `…/actions/runs?branch=<rama>`.

## 7. No cubierto

- No se ejecutó la CI real ni los tests de Gradle, Flutter o Angular del estado combinado. Lo único que corrió fueron los
  verificadores Python y los generadores.
- `yarn install --immutable` sobre `#637 + #633` combinados: no corrió.
- La resolución de §5 paso 6 está **simulada**: verifiqué que regenerar arregla los 4 generados y que las fallas restantes
  son exactamente las cifras e índices listados. No escribí la versión final de esos archivos.
- No revisé la lógica de los PRs (eso es la revisión de cada uno), ni si el R0 de #620 sobre los controladores esqueleto
  queda bien combinado con los lotes de la Ola 2 (§2). Git los combina sin conflicto, pero conviene mirarlo en la revisión.
- Los rojos de CI de #618, #614 y #642 se reportan tal cual, sin diagnosticarlos.
