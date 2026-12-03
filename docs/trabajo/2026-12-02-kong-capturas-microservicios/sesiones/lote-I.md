# Lote I — Correcciones de frontera sin servicio nuevo (H4.S5.M1–M3)

Rama: `claude/kong-i-fronteras`, creada desde `origin/pablo/plataforma/kong-capturas-microservicios`. Rol: `sesiones/EJECUTOR.md`.
Decisión de Pablo (2026-12-03): cortar las lecturas de esquema ajeno (98.1.1). Hoy son una «divergencia aceptada»
marcada `INVARIANTE-11 DECLARADO` (`planes/informes/auditoria-backend.md:60-75`, `scripts/auditar_backend.py:232`).

## Microtareas
| ID | Hoy | Qué |
|---|---|---|
| H4.S5.M1 | `servicios/erp/.../infraestructura/PeriodoRepositorio.java:152-163`, `PresupuestoRepositorio.java:130-193` (y la nota de `CierresDelEjercicioRepositorio.java:15`) leen `nucleo_financiero.asiento_contable`, `movimiento_contable` y `cuenta_contable` | `erp` obtiene esos saldos por la API de `nucleo-financiero` (buscá primero si ya existe un endpoint de mayor o balance; si no, uno de solo lectura, mínimo, con su contrato OpenAPI) o por una proyección alimentada por evento. Elegí lo coherente con el patrón existente y registrá por qué. |
| H4.S5.M2 | `servicios/cumplimiento/.../LimiteRepositorio.java:54-116` lee `nucleo_financiero.consumo_limite` y `cuenta_billetera` | Igual: API de `nucleo-financiero` o proyección. El resultado de CU40 (evaluación de límites) no puede cambiar: test antes/después. |
| H4.S5.M3 | `servicios/publicidad/.../CU110AltaDeAnunciante.java:177` y `CreativaRepositorio.java:88-94` leen `organizador.organizador` | Estado del organizador por API de `organizador` (o evento). La FK cruzada del modelo, si existe, se reemplaza por la referencia lógica (97.1: el cambio va en el modelo, `scripts/modelo.py` → `generar_ddl.py`, nunca DDL a mano). |

En los tres: quitar el marcador `INVARIANTE-11 DECLARADO`, revocar el `GRANT` cruzado del rol `svc_*` en el
mecanismo de permisos generado (no a mano), actualizar `planes/informes/auditoria-backend.md` y que
`python3 scripts/auditar_backend.py` deje de listarlas.

## Archivos tuyos
`servicios/erp/**`, `servicios/cumplimiento/.../LimiteRepositorio.java` y lo que lo consume, `servicios/publicidad/**`,
y en `servicios/nucleo-financiero/**` y `servicios/organizador/**` **solo archivos NUEVOS** (controlador o consulta de
lectura) más el contrato OpenAPI de esa lectura. Más: generadores de permisos y modelo (solo lo de estas tres fronteras),
`planes/informes/auditoria-backend.md` y `evidencia/H4.S5.*`.

## NO se toca
Archivos existentes de `nucleo-financiero` que cambian las ramas del MVP (`CU11RetirarSaldo`, `ConsultarRetiro`,
`ResolucionDeRetiro`, `ActoDeOperador`) ni los de `cumplimiento` de EJEC-7 (`CU02`, `CU43`, `CU46`). Antes de tocar un
archivo existente, `git diff --name-only origin/dev...origin/claude/mvp-*`: si aparece, pedilo en `sesiones/pedidos/I.md`.

## Llamadas entre servicios (98.2 y 98.6)
Timeout explícito, autenticación de servicio como la que ya usan otras llamadas internas del proyecto (buscala y copiala),
degradación declarada (qué hace `erp`/`cumplimiento`/`publicidad` si el dueño no responde) y test de esa caída.
`cumplimiento` evalúa límites de dinero: si el dueño no responde, **falla cerrado** (no autoriza), nunca abierto.

## DoD
`grep -rn 'nucleo_financiero\.\|DSL.name("nucleo_financiero"' servicios/erp/src/main servicios/cumplimiento/src/main` → 0;
lo mismo con `organizador` en `servicios/publicidad/src/main`; `./gradlew :servicios:erp:test :servicios:cumplimiento:test
:servicios:publicidad:test` y sus `integrationTest` (Testcontainers, PostgreSQL real) en verde; verificación de deriva en
verde; prueba de caída del dueño (servicio apagado de verdad, 98.8.4). Una sola build de Gradle a la vez.
No mergea hasta la tanda 2 del MVP (`nucleo-financiero` lo cambia EJEC-10).

## H4.S5.M6 — Tablas AML, listas y ROS de `auditoria` (09) a `cumplimiento` (12) (2026-12-03, tras la tanda 2)
Rama nueva `claude/kong-i6-aml-cumplimiento` desde `origin/dev` (`fc627d869` o posterior, ya con EJEC-7). PR draft a `dev`.
Gate cumplido: EJEC-7 (#566) entró a dev con la tanda 2 (#578).

1. **Inventario primero**: qué tablas de `docs/entidades/09_auditoria_reportes.puml` son de AML, listas de cumplimiento
   o ROS; quién las lee y las escribe (grep en `servicios/*/src/main`, permisos `svc_*` generados, seeders, vistas). Si
   alguna NO es claramente de cumplimiento, no se mueve: se registra como ambigüedad con el supuesto.
2. **Fuente de verdad del esquema**: el modelo `.puml` → DDL generado (regla 97.1). Nada de DDL a mano.
3. **Expand → migrate → contract** (97.3.5): (a) expand: las tablas nacen en `cumplimiento`; (b) migrate: copia
   idempotente con conteos antes y después, en la base efímera del CI y en la tuya; el código de `cumplimiento` lee y
   escribe las nuevas; (c) contract (quitar las de `auditoria`): **solo** después de un conteo en TEST. Si no tenés
   acceso a TEST, el contract queda como microtarea aparte `A MEDIAS` con el comando exacto para el orquestador. No lo
   ejecutes contra ninguna base compartida.
4. Las tablas de bitácora son **append-only** (regla 91.1.3): la migración copia, no reescribe; los permisos revocados
   se mantienen en el dueño nuevo.
5. `auditoria` deja de tener permisos sobre ellas (generador de permisos), y ningún servicio lee el esquema ajeno
   (98.1.1): `grep` en `servicios/*/src/main` → 0 lecturas cruzadas.

Archivos tuyos: los dos `.puml`, el generador de DDL y de permisos (solo lo de estas tablas), `servicios/cumplimiento/**`
y `servicios/auditoria/**` en lo que toque estas tablas, seeders de esas tablas, `evidencia/H4.S5.M6*`.
NO se toca: nada de las ramas vivas del MVP (`git diff --name-only origin/dev...origin/claude/mvp-*` antes de editar un
archivo existente; si aparece, pedilo en `sesiones/pedidos/I.md`).

DoD: verificación de deriva en verde (fuente ↔ base ↔ jOOQ/ORM), conteos antes y después pegados, seeder dos veces
(idempotente), `./gradlew :servicios:cumplimiento:test :servicios:auditoria:test` y sus `integrationTest` con PostgreSQL
real en verde, `verificar_boveda.py` TODO OK y CI del PR por job. Una sola build de Gradle a la vez.
