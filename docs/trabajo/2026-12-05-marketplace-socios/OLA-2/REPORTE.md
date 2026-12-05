# Reporte — Ola 2 del marketplace: orquestadora (contrato primero)

> **AVANCE: 11 / 50 — 22,0 %.** (microtareas HECHO / total del [PLAN.md](./PLAN.md) de la Ola 2; las 38 de H2.S1–H2.S7 son de los lotes L1–L4 y están en TODO; H2.S0.M12 —PR con CI— queda EN CURSO hasta el comentario final.)

- Fecha: 2026-12-05 · Plan: [PLAN.md](./PLAN.md) · Lotes: [LOTES-OLA-2.md](./LOTES-OLA-2.md) · Rama: `claude/marketplace-ola2-plan`
  (base `origin/claude/marketplace-ola1-plan`, PR #613 todavía sin mergear) → PR a `dev`.
- Peldaño de evidencia alcanzado, por área:
  - **Esquema, semillas e invariantes de base: VERIFIED** contra PostgreSQL 16 real recién creada (aplicar EXIT=0 en base
    vacía y en segunda aplicación, humo 0 FALLA, verificaciones EXIT=0, 2.ª corrida de semillas 0 filas, 37 invariantes en
    tres niveles 37 PASS / 0 FAIL, semillas de demo EXIT=0).
  - **Contratos y capa web: TESTED.** Cuatro contratos aditivos, clientes regenerados, los cuatro servicios compilan con
    jOOQ introspectando la base real; webTest 532/0 (incluye las 24 pruebas nuevas de las matrices transitorias y la
    sábana de seguridad de cada servicio), test 358/0, integrationTest de nucleo-financiero 577/0 y de publicidad 81/0 tras
    corregir un TEST_BUG. Las 44 operaciones nuevas responden **501 a propósito**: no hay comportamiento de negocio que
    verificar todavía (lo cierran L1–L4).
  - **Bóveda: verificador sin fallas; criterios sin divergencias.**
  - **CI del PR: pendiente** al escribir esto (se completa en el comentario final del PR).

## Completado

| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H2.S0.M1 | PLAN de la Ola 2 con H2 en 7 subtareas y 38 microtareas con CA, DoD y lote | `test -f OLA-2/PLAN.md` | PASS |
| H2.S0.M2 | ADR-065 (saldo por socio, retiro como retiro de billetera, roles por socio, KYB, portal) con 6 secciones e índice | `python3 -I scripts/verificar_boveda.py` | EXIT=0 · `evidencia/h2-boveda.txt` |
| H2.S0.M3 | CU-143…CU-150 (13 secciones, errores correlativos, ≥ 4 flujos alternativos, ≥ 3 gherkin, «Ver también» recíproco) e índice (129 casos) | `verificar_boveda.py` + `verificar_criterios.py` | EXIT=0 / EXIT=0 · `evidencia/h2-boveda.txt` |
| H2.S0.M4 | Modelo en la fuente de verdad: M14 (5 tablas nuevas + 3 columnas del socio + `rol` del representante), M10 (`socio_comercial_id` en cuenta, retención e instrumento; tipo `SOCIO_COMERCIAL`; `instrumento_fondeo.usuario_id` NULL), M12 (`cribado_contraparte`); fichas de negocio; DDL generado | `python3 scripts/generar_ddl.py` | 380 tablas · «Sin pendientes a nivel de datos» · `sin_resolver: []` · `evidencia/h2-esquema-aplicar.txt` |
| H2.S0.M5 | R-PUB-12/13/14, R-BIL-34/35, R-UIF-14 en `Restricciones.md` → `restricciones.sql` | `psql -f evidencia/h2-invariantes.sql` | 37 PASS / 0 FAIL · `evidencia/h2-invariantes.txt` |
| H2.S0.M6 | Semillas: política `INVITACION_SOCIO`, permiso `PORTAL_SOCIO` al rol `ANUNCIANTE`, rol de servicio `SERVICIO_NUCLEO_FINANCIERO`, 24 términos de sentimiento PROPUESTOS | `psql -f sembrar.sql` dos veces | 1.ª 1143 filas, 2.ª **0** · conteos 1/1/1/24 · `evidencia/h2-esquema-aplicar.txt` |
| H2.S0.M7 | Contratos aditivos: publicidad 1.4.0 (`/socios`, 32 operaciones), nucleo-financiero 1.10.0 (`/billeteras-de-socio`, 7 + `EntradaRetencion.socioComercialId`), identidad 1.3.0 (`/usuarios-de-socio`, 2), cumplimiento 1.2.0 (`/cribados`, 3); clientes Dart/Angular/TS, Postman y catálogo de operaciones regenerados | `./gradlew generateOpenApiClients --no-parallel --no-build-cache` | EXIT=0 · `evidencia/h2-clientes-generados.txt` |
| H2.S0.M8 | Prefijos nuevos en `modelo.PREFIJOS` (y `/billeteras-de-socio` en rutas sensibles de Kong); Kong regenerado (81 rutas) | `python3 scripts/generar_gateway.py --verificar` | EXIT=0 · `evidencia/h2-gates-ci-locales.txt` |
| H2.S0.M9 | Controladores 501 transitorios con `@Permiso`/`@PermisoAlternativo` en los 4 servicios + matriz web mínima; los 4 compilan | `./gradlew …spotlessCheck compileTestJava testBarrido webTest` | EXIT=0 · webTest 532/0 · `evidencia/h2-gradle-web.txt`, `h2-gradle-test.txt`, `h2-integration.txt` |
| H2.S0.M10 | Guiones de la CI en local sobre el árbol final | 21 guiones | 21 × EXIT=0 · `evidencia/h2-gates-ci-locales.txt` |
| H2.S0.M11 | `LOTES-OLA-2.md`: L1–L4 con archivos exactos, CA, DoD y prompt completo; propiedades y compose de TEST declarados por la orquestadora para que ningún lote toque despliegue | `python3 -I evidencia/h2-s0-m11-disjuncion.py` | 0 choques entre lotes ni contra la Ola 1 · `evidencia/h2-s0-m11-disjuncion.txt` |

## A medias

### H2.S0.M12 — PR a dev con CI esperada
- Qué anda: rama empujada y PR abierto (ver comentario final del PR con SHAs).
- Qué no anda: al escribir esto la CI no había terminado.
- Qué falta exactamente: esperar la CI, corregir los rojos atribuibles y dejar el comentario final con SHAs, CI y lotes.
- Dónde quedó: rama `claude/marketplace-ola2-plan`; compila y las suites locales de arriba están en verde.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1–M5, H2.S2.M1–M4, H2.S3.M4–M5, H2.S4.M1–M3, H2.S5.M4–M5, H2.S7.M1–M3 | TODO | Lote L1 (prompt listo en LOTES-OLA-2.md) |
| H2.S5.M1–M3, H2.S6.M1–M5 | TODO | Lote L2 (prompt listo) |
| H2.S1.M6–M7, H2.S2.M5, H2.S3.M1–M3 | TODO | Lote L3 (prompt listo) |
| H2.S4.M4–M5, H2.S5.M6, H2.S6.M6, H2.S7.M4 | TODO | Lote L4 (prompt listo) |
| Despliegue de `apps/portal-socios` en TEST (compose/Coolify/Kong de un front nuevo) | TODO | Orquestadora o despachadora tras L4 (no es de ningún lote para no compartir `generar_compose.py`) |
| Reclasificación del saldo histórico de `OBLIGACION_ALIADOS` a las cuentas de socio | BLOQUEADO (`DECISION_REQUIRED`) | Contabilidad decide si se reclasifica y con qué contra-asiento (ADR-065, Consecuencias) |
| Retiros del socio en producción | BLOQUEADO (`DECISION_REQUIRED`, legal) | Dictamen L-11 (D4, ADR-057); hasta entonces la bandera queda apagada por omisión |
| Contenido real de las listas restrictivas para el cribado | BLOQUEADO (`DECISION_REQUIRED`) | Fuente y licencia de los datasets (UIF/ONU/OFAC) a confirmar por cumplimiento (A2-11); L3 trabaja contra un doble declarado en tres niveles |

## Evidencia

Todo en `evidencia/` de esta carpeta (texto; no hay capturas: esta sesión no tiene cambio visual).

| Archivo | Qué demuestra |
|---|---|
| `h2-esquema-aplicar.txt` | PG16 recién creada: `generar_ddl` EXIT=0, `aplicar.sql` EXIT=0 en vacía y sembrada, humo 0 FALLA, verificaciones EXIT=0, semillas 1143 → 0, tablas y columnas nuevas presentes con su nulabilidad, demo EXIT=0 |
| `h2-invariantes.sql` / `h2-invariantes.txt` | R-PUB-12/13/14, R-BIL-34/35, R-UIF-14 y el CHECK del rol en tres niveles: 37 PASS / 0 FAIL (y la corrida anterior 35/2 con su causa) |
| `h2-boveda.txt` | `verificar_boveda` EXIT=0 (129 casos · 380 tablas · 355 entidades · 217 restricciones · 63 ADR) y `verificar_criterios` EXIT=0 |
| `h2-clientes-generados.txt` | `generateOpenApiClients` EXIT=0 |
| `h2-gradle-web.txt` | spotlessCheck, compileTestJava, testBarrido y webTest de los 4 servicios: EXIT=0; 46 + 142 + 240 + 104 pruebas web, 0 fallas |
| `h2-gradle-test.txt` | `test` de los 4 servicios: 19 + 112 + 203 + 24, 0 fallas |
| `h2-integration.txt` | integrationTest publicidad (81, 1 falla → TEST_BUG corregido) y nucleo-financiero (577/0); ArranqueTest de los 4 en verde tras la corrección |
| `h2-gates-ci-locales.txt` | 21 guiones de la CI, todos EXIT=0 |
| `h2-s0-m11-disjuncion.py` / `.txt` | Lotes disjuntos: L1 45, L2 20, L3 24, L4 6 entradas; 0 choques entre sí y con L1–L4 de la Ola 1 |

```text
$ psql -f evidencia/h2-invariantes.sql
 pass | fail
   37 |    0
$ psql -f 60_semillas/sembrar.sql   # corrida 2
filas insertadas: 0
$ python3 -I scripts/verificar_boveda.py
          cifras vigentes: 129 casos de uso · 380 tablas · 355 entidades · 217 restricciones · 63 ADR
EXIT=0
$ ./gradlew …webTest (4 servicios)
BUILD SUCCESSFUL · publicidad 46/0 · nucleo-financiero 142/0 · identidad 240/0 · cumplimiento 104/0
```
- Artifact de capturas: ninguno (sin cambio visual en esta sesión).

## No cubierto

- **Comportamiento de negocio de las 44 operaciones nuevas**: todas responden 501; nada de KYB, catálogo, billetera ni
  retiro está implementado (lo hacen L1–L4). Las matrices web solo fijan 401/403/existencia de la ruta.
- **Regla 91.6 (asientos, idempotencia, cuadre, reversa, redondeo)**: no aplica todavía porque no se movió un centavo; es
  DoD obligatorio de L2.
- **Regla 98.8 (saltos, contrato, duplicado, caída del dependido, traza)**: no ejercitada; es DoD de L1 y L2.
- `integrationTest` completo de identidad y cumplimiento: solo se corrió su ArranqueTest; el resto lo corre la CI.
- `contractTest` y `sagaTest` de los servicios: los corre la CI.
- La bóveda de entidades **ajenas** desfasada en la base (ver Riesgos): no se regeneró.

## Desvíos del plan

- **El retiro del socio va por nucleo-financiero, no por `entregas`.** El encargo listaba «entregas (desembolsos)» para
  leer; el descubrimiento mostró que nucleo ya tiene el retiro de billetera completo (CU-11: `orden_retiro`,
  `instrumento_fondeo` con enfriamiento, step-up, retención primero). ADR-065 lo justifica; `entregas` queda para el canje
  de ADR-057. El PLAN compartido (H2.S6) decía «retiros a cuenta verificada con 72 h…» sin fijar servicio: no lo contradice.
- **La bóveda generada se commitea en parte.** `generar_boveda.py` reescribe todo `docs/Modelos/`, y en la base había notas
  de **otras** sesiones sin regenerar (p. ej. `evidencia_step_up_consumida`, `etapa`, `subasta_cupo`) cuyas entidades no
  tienen caso de uso: regenerarlas pone en rojo el verificador por algo ajeno. Se commitearon solo las notas nuevas de las
  6 entidades de la Ola 2, sus relaciones y los fragmentos de notas existentes que nombran lo nuevo (filtrado por hunks del
  diff generado, no editado a mano).
- **R-BIL-35 se apoya en el índice existente** en vez del índice propio que se escribió primero (ver Decisiones A2-12).
- **`ArranqueTest` de los 4 servicios**: se agregaron los prefijos nuevos a su copia de `modelo.PREFIJOS` (TEST_BUG; no
  estaba previsto en el plan).
- **Variables de compose de TEST** (`SOCIOS_RETIROS_*`, `PORTAL_SOCIOS_URL`) y sus propiedades en `application.yml` las
  declaró la orquestadora para que L2 y L3 no compartan `generar_compose.py`.
- **`publicidad.yaml`**: además de agregar las operaciones al final, se subió `info.version` a 1.4.0 con su nota de cambios
  (regla 98.1.3) y se agregaron dos líneas de comentario en el bloque de errores nuevo para los códigos que devuelven
  identidad y cumplimiento (los exige `verificar_criterios.py` en el contrato del servicio dueño del CU).

## Riesgos residuales

| Riesgo | Impacto | Mitigación |
|---|---|---|
| Conflictos de merge con la orquestadora de la Ola 1 (PR #613 sin mergear) en `14_publicidad_campanas.puml`, `Restricciones.md`, `modelo.py`, `generar_ddl.py`, `publicidad.yaml`, `sql/**` generado, Postman y catálogos | merge manual | Solo se agregaron bloques; esta rama sale de la de la Ola 1. Lo generado se regenera tras el merge |
| Números CU-143…150 / ADR-065 también tomados por la Ola 3 (en paralelo) | verificador en rojo al mergear la segunda | Reservados en PLAN y LOTES (A2-9); renumera la segunda en entrar |
| Bóveda de entidades ajenas desfasada en la base (11 entidades sin nota ni caso de uso: `evidencia_step_up_consumida`, `evidencia_step_up_entrega`, `solicitud_recuperacion_acceso`, `pedido_refondeo`, `puja_subasta`, `subasta_cupo`, `turno_del_grupo`, `verificacion_cuenta_destino`, `desbloqueo_etapa`, `etapa`, `disponibilidad_servicio_dia`) | la próxima sesión que regenere la bóveda completa la encuentra en rojo | Fuera de alcance (regla 00 §3): registrado acá para sus dueños |
| Clave basura preexistente en `publicidad.yaml` (Ola 1): `AliadoDelCatalogo.logoUrl` tiene una coma dentro de un mapa de flujo y crea la propiedad `si lo tiene` | un cliente estricto podría generar un campo raro | Avisar a la orquestadora de la Ola 1; no se tocó (archivo de la Ola 1) |
| Retiro de billetera sin instrucción automática al proveedor en producción (`validar_flujos` H8-01) | un retiro del socio quedaría AUTORIZADO sin pagarse fuera de TEST | Hereda el hueco de CU-11 (F3.S5.M2); L2 lo declara; además la bandera está apagada en producción |
| `PORTAL_SOCIOS_URL` vacía en TEST si nadie la carga en Coolify | enlaces de invitación rotos | L3 hace que identidad no arranque con la URL vacía fuera de local (CA de L3) |
| Consulta sincrónica nucleo → publicidad para autorizar | si publicidad cae, el socio no ve su saldo | Falla cerrado declarado (503) — preferible a mostrar o mover dinero sin saber quién pide (98.2.4) |

## Decisiones y ambigüedades

| # | Decisión o supuesto | Confirma |
|---|---|---|
| A2-1 | Paquete KYB de D11 con los documentos obligatorios como configuración | Legal |
| A2-2 | 72 h de enfriamiento, sin comisión ni mínimo, solo saldo liberado: configuración | Cumplimiento |
| A2-3 | «Versión inicial lista» = socio ACTIVO + al menos una publicación cargada | Pablo |
| A2-4 | Los productos del socio pasan por la moderación existente (CU-112) | Pablo |
| A2-5 | Rol global `ANUNCIANTE` + rol por socio en el vínculo; sin catálogo de roles paralelo | Pablo |
| A2-6 | Segundo factor del retiro = step-up TOTP existente | — |
| A2-7 | 24 términos de sentimiento: catálogo interno PROPUESTO, no oficial | Pablo |
| A2-8 | Solo ADMIN retira | — (D14) |
| A2-9 | Reserva de CU-143…150 y ADR-065 | Mergeadora |
| A2-10 | Protegidos: NIT, razón social, matrícula, domicilio legal, representante legal | Pablo |
| A2-11 | Cribado contra un doble declarado hasta importar los datasets de listas desde su fuente | Cumplimiento |
| A2-12 | Una cuenta bancaria es de un solo negocio (el índice existente lo impone) | Cumplimiento |
| — | Rol de servicio nuevo `SERVICIO_NUCLEO_FINANCIERO` solo para `consultarRepresentacion`; su credencial se aprovisiona en el entorno | Quien opera TEST |
| — | Datos de prueba: todos SINTÉTICOS (socios «Socio sintetico … SRL», NIT `SINT-000n`, correos `ejemplo.invalid`); ningún dato de persona real | — |
