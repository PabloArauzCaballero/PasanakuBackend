# Integración anticipada del marketplace (rama `claude/mkt-integracion`)

> **Referencia para el merge final. NO se mergea a dev.** Los PRs se integraron en el orden de `ORDEN-DE-MERGE.md` (#655) sobre `origin/dev` `aa8edf9ef`.
> Resultado: 14 de 14 PRs integrados; 2 resoluciones de contenido escrito a mano (#619, #642), el resto son generados o ejemplos del simulado.

- Fecha: 2026-12-06 · Rama: `claude/mkt-integracion` · Excluidos por instrucción: #622 (semilla de categorías, espera OK de Pablo) y #631 (fuera del documento).
- Peldaño de evidencia (regla 30): **RUNS parcial** — merges, generadores sin diff y verificadores Python ejecutados; esquema + semillas aplicados dos veces en PG16. No se ejecutó ningún test de Gradle/Flutter/Angular ni CI (ver §5).
- Los heads de los PRs **cambiaron** respecto de `ORDEN-DE-MERGE.md`; los SHAs de abajo son los integrados hoy.

## 1. PR por PR

| # | PR | SHA integrado | Entró | Resolución |
|---|---|---|---|---|
| 1 | #616 L1 tienda | `4938b1a022` | con choque | 4 ejemplos del simulado `publicidad` (add/add vs. relleno que dev regeneró en `53544d013`): se toman los del PR |
| 2 | #630 L2 reseñas | `d4d263d381` | con choque | 10 ejemplos del simulado `publicidad` (igual): los del PR |
| 3 | #618 L3 app | `8ff54bd164` | limpio | — |
| 4 | #614 íconos 3D | `bab5e5d65d` | limpio | — |
| 5 | #620 orquestadora Ola 2 | `398c8ecf85` | limpio | — |
| 6 | #619 orquestadora Ola 3 | `e9aa4e23f6` | **14 archivos** | ver §2 |
| 7 | #641 Ola 2 · L1 socios | `e36dcd4a24` | con choque | 30 ejemplos `publicidad` → los del PR; barril Dart `nucleo-financiero` → el de la integración |
| 8 | #636 Ola 2 · L2 billetera | `63ad98c7df` | con choque | 7 ejemplos `nucleo-financiero` → los del PR. **Rompe `generar_compose.py`** (§3) |
| 9 | #639 Ola 2 · L3 cumplimiento | `12a04f8f44` | con choque | 41 ejemplos del simulado (se conserva el editado a mano) y `generar_compose.py` (unión) |
| 10 | #637 Ola 2 · L4 portal | `6db2227819` | con choque | solo el barril Dart generado de `nucleo-financiero` |
| 11 | #638 Ola 3 · L1 conversaciones | `aa896bd9a7` | limpio | — |
| 12 | #640 Ola 3 · L3 app | `42c6a989b4` | limpio | — |
| 13 | #633 Ola 3 · L4 bandeja | `b0e8ffa39c` | limpio | — |
| 14 | #642 Ola 3 · L2 tiempo real | `6a7b8a6a51` | **2 archivos** | ver §2 |

## 2. Resoluciones

**Ejemplos del simulado (`packages/simulado/ejemplos/**`, add/add).** `generar-ejemplos.mjs` crea el ejemplo si falta y **conserva** el editado a mano. Dev y las orquestadoras traen el relleno generado; cada lote trae los suyos editados. Regla aplicada: gana el lado que difiere del relleno (comparado contra `origin/dev` y `origin/claude/marketplace-ola2-plan`). Ningún archivo estaba editado en ambos lados. *Al mergear cada lote a dev, el choque aparece y se resuelve igual (o se evita haciendo `git merge origin/dev` en el lote y quedándose con los suyos).* En #639 el sentido varió: `publicidad` y `nucleo-financiero` quedaron del lado de #641/#636, `cumplimiento` e `identidad` del de #639.

**Barril Dart `clientes/dart/nucleo-financiero/lib/aportaya_cliente_nucleofinanciero.dart`** (#641, #637). Generado; el PR tiene la versión previa a #620 (sin `cuenta_bancaria_de_socio`). Se queda la de la integración. No regeneré con `./gradlew generarClientes` (ver §5). Al merge real, el lote debe tomar la de dev tras mergear #620.

**#619 (14 archivos, igual que en `ORDEN-DE-MERGE.md` §5 paso 6).**
- Generados tomados y regenerados: `docs/catalogo-de-datos.md`, `scripts/metadata_enriquecida.json`, `catalogo-datos.json` (auditoría), `postman/kong/humo-kong.postman_collection.json`.
- `docs/Arquitectura/_Arquitectura.md`: las tres filas (ADR-065, 070, 071).
- Cifras a mano → las de `verificar_boveda.py`: **137 casos de uso · 393 tablas · 355 entidades · 224 restricciones · 65 ADR**. Archivos: `README.md`, `docs/Seguridad.md`, planes `00`, `01`, `02`, `05`, `06`, `07`, `18` (conflicto) y `17` (sin conflicto, "129 CU" → 137), más `docs/CasosDeUso/_CasosDeUso.md` (`total_casos: 137`).
- Pendiente de confirmar al merge real: si #620 y #619 cambian cifras entre hoy y entonces, volver a leer "cifras vigentes" de `verificar_boveda.py`.

**#642 (2 archivos).** `infra/seeders/minimos/manifiesto.json` (entrada del generador): `orden` con `28-terminos-sentimiento.json` y `31-plantillas-del-chat.json`; `sql/60_semillas/sembrar.sql` regenerado con `generar_semillas.py`. #622 (excluido) agregaría `27-categorias-comerciales.json` y chocaría igual.

## 3. Arreglos que cada PR debe traer él mismo

| PR | Qué falla en la integración | Arreglo |
|---|---|---|
| **#636** | `generar_compose.py` (y `--coolify`) sale con error: *"Variables que ningun valor cubre"*: `NUCLEO_FINANCIERO_SERVICIO_TELEFONO` y `…_TOTP_SEMILLA` (`application.yml:122-123`). `SOCIOS_KYB_*` de #641 ya no falla en este head. | Agregar ambas a `DE_DESARROLLO` (`""`) y `DE_ENTORNO` (`${…:-}`), junto a `INVERSIONES_SERVICIO_*`, y regenerar `docker-compose.coolify.yml`. Commit `4b7b144c6` de esta rama es el parche de referencia (**no** es del PR). |
| **#636** | `verificar_seguridad.py`: SQL concatenado en `servicios/nucleo-financiero/src/test/.../socios/CU149ReversaDeRetiroPagadoTest.java:73` | Parametrizar la consulta del test |
| **#636** | `verificar_criterios.py`: CU-14 · «cuenta del negocio registrada hace menos de 72 horas … 422 AP-CU11-03» sin criterio en la bóveda | Agregar el criterio al CU, o ajustar el nombre del test |
| **#630** | `verificar_criterios.py` (ya falla en su propio head): CU-141 · «reseña ya denunciada que se oculta … 404 y no 409» sin criterio | Igual |
| #636 | `spotlessJavaCheck` de nucleo-financiero (5+ archivos de `socios/`, p. ej. `CU149CuentaDelNegocioDeSocio.java`, `ConfiguracionDeSocios.java`) y `testBarrido` (tamaño de archivo ≤ 300 líneas): `CU149CuentaDelNegocioTest.java` 382 | `./gradlew :servicios:nucleo-financiero:spotlessApply`; partir el test |
| #639 | `testBarrido` (≤ 300 líneas): cumplimiento `CU143CribadoDeContraparteTest.java` 462 y `CribadosControllerWebTest.java` 305; identidad `InvitacionesDeCuenta.java` 363 y `BaseDeInvitacionDeSocio.java` 322 | Partir esos archivos (los de identidad pueden venir de #641/#639: confirmar al corregir) |
| #641, #639 | Con las variables que ya traen sus heads, el compose generado **no falla** en la integración (el bloqueo de `ORDEN-DE-MERGE.md` §3.1 ya no aparece para ellos); el de #639 une `CRIBADO_DOBLE_*` con `SOCIOS_KYB_*` y hay que repetir esa unión si #639 entra antes que #641 | `merge origin/dev` y regenerar compose |
| #642 | Su CI estaba rojo por `docs/Seguridad.md` (cifra de restricciones): resuelto por las cifras de §2 una vez mergeado #619 | `merge origin/dev` tras #619 |
| #638, #640, #633 | Entran limpios sobre #619; sin arreglos propios detectados | `merge origin/dev` para que corra su CI |

Los tres lotes de la Ola 2 y los tres de la Ola 3 siguen necesitando `git merge origin/dev` para que GitHub corra su CI.

## 4. Verificación sobre la rama (salidas literales abajo, recortadas)

Tras cada merge: los 8 generadores + `catalogo_de_datos.py --escribir` + `generar_compose.py [--coolify]` dejaron `git status` **vacío** (sin diff), salvo lo ya anotado en §3. Estado final (`HEAD` de la rama):

```text
verificar_boveda.py       rc=0  TODO OK   (137 CU · 393 tablas · 355 entidades · 224 restricciones · 65 ADR)
verificar_seguridad.py    rc=1  1 FALLAS  CU149ReversaDeRetiroPagadoTest.java:73 — SQL concatenado   [#636]
verificar_criterios.py    rc=1            CU-14 (#636) y CU-141 (#630) sin criterio en la bóveda
verificar_carriles.py     rc=0  TODO OK (con avisos: kyc sin ficha de carril — preexistente en dev)
generar_gateway.py --verificar  rc=0
generar_compose.py --verificar  rc=0
```

Esquema en PG16 efímero (`postgres:16`, contenedor descartado):

```text
sql/aplicar.sql                 pasada 1 rc=0 · pasada 2 rc=0   (solo NOTICE "already exists/skipping")
sql/60_semillas/sembrar.sql     pasada 1 rc=0 · pasada 2 rc=0   (ON_ERROR_STOP, 0 ERROR)
sql/61_dev/sembrar_dev.sql      sin app.entorno: "SEMILLAS DE DEV BLOQUEADAS" (guarda por diseño)
                                con PGOPTIONS="-c app.entorno=dev": pasada 1 rc=0 · pasada 2 rc=0
```

## 5. No cubierto

- **Tests** (Gradle, Flutter, Angular), CI real, E2E: no corridos. Solo compilación de Gradle (resultado en §6).
- La idempotencia de semillas se verificó por **código de salida 0 en la segunda corrida**, no por conteo de filas antes/después.
- No se regeneraron clientes (`./gradlew generarClientes`) ni se corrió `yarn install --immutable` sobre #637 + #633.
- Verificación de deriva (regla 97.2) más allá de `generar_ddl.py` sin diff: no ejecutada.
- La lógica de los PRs no se revisó; solo se integró.

## 6. Resultado de `./gradlew build -x test`

Comando: `./gradlew build -x test -x jacocoTestCoverageVerification --continue --no-daemon` con PG16 en `127.0.0.1:5433` (esquema + semillas aplicados; jOOQ lo necesita). Sin `-x jacocoTestCoverageVerification` falla `comun-web` por cobertura 0,39 < 0,57, que es un artefacto de saltear los tests.

```text
BUILD FAILED in 38s · 337 actionable tasks
compilación: sin errores en ningún módulo (todos los compileJava/compileKotlin/assemble/bootJar del log en verde)
FAILED  :servicios:nucleo-financiero:spotlessJavaCheck   [#636]
FAILED  :servicios:cumplimiento:testBarrido              [#639]  tamano-archivo: 2 archivos > 300 líneas
FAILED  :servicios:identidad:testBarrido                 [#639]  tamano-archivo: 2 archivos > 300 líneas
FAILED  :servicios:nucleo-financiero:testBarrido         [#636]  tamano-archivo: 1 archivo > 300 líneas
```

Veredicto: **compila todo**; el `build` completo queda en rojo por 4 gates de estilo/tamaño de lotes de la Ola 2 (§3). Nota: la primera corrida cortó a mitad por el entorno; la segunda completó.
