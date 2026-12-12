# Plan — L13 · Reportes del backoffice: permisos, consultas y error visible

- Fecha: 2026-12-12 · Repos afectados: PasanakuBackend · Rama: `claude/l13-reportes-permisos-20261212` · Predecesor: ninguno
- Resultado observable: una persona del backoffice con el permiso del reporte ejecuta cualquiera de los 10
  reportes sembrados (CU-58) desde Configuración → Reportes y obtiene filas o un «0 filas» verdadero; si algo
  falla, la pantalla muestra el mensaje y el **ID de petición** del error, nunca un vacío ni un «tardó demasiado» falso.
- Kill-test: correr cada `consulta_base` sembrada **como `svc_auditoria`** contra Postgres real, con los
  parámetros ligados como los liga `EjecutorDeConsulta`. Antes del cambio: 9 de 10 fallan (`42P01`).

## Hallazgos (fase 1, con evidencia en `evidencia/01-reproduccion.txt`)

1. **Permisos / esquema** — `svc_auditoria` tiene `search_path = auditoria, catalogo, comun` y ningún GRANT sobre
   `aportes`, `grupos`, `identidad`, `garantia`, `organizador`, `nucleo_financiero`, `cumplimiento`
   (`sql/00_base/02_esquemas.sql:550`, `03_permisos.sql:12-16`). Las definiciones usan nombres sin esquema →
   `42P01 relation "…" does not exist` en 9/10.
2. **Marcador** — `EjecutorDeConsulta.MARCADOR` (`:nombre`) también captura el `::date` de un cast
   (CONCILIACION_DIARIA) → `ParametroSinValor("date")`.
3. **Ligado sin tipo** — los valores viajan como `varchar` → `42883 operator does not exist: uuid = character varying`.
4. **Definiciones desfasadas del modelo** — columnas inexistentes (`c.titular_usuario_id`, `o.monto_total`,
   `t.numero_turno`, `mf.registrado_en`, `ro.registrado_en`) → `42703`.
5. **El error se tapa** — `CU58EjecutarReporte` atrapa **toda** `DataAccessException` y la informa como
   `AP-CU58-04` «tardó más de lo permitido» y deja `TIEMPO_EXCEDIDO` en el historial. El formulario
   (`formulario-de-ejecucion.ts`) muestra solo el mensaje, sin el ID de petición.

## Alcance
- IN: `servicios/auditoria` (ejecutor, CU-58 y sus tests); `scripts/modelo.py` + `scripts/generar_ddl.py` (GRANT de
  lectura por columna para reportes, regenerando `sql/00_base/03_permisos.sql`);
  `infra/seeders/minimos/19-reportes-y-retencion.json` (+ su SQL generado); `apps/backoffice/src/app/rutas/configuracion/reportes/**`;
  script de verificación `scripts/verificar_reportes_sql.sh`.
- OUT: endpoints de lectura en los servicios dueños (ver Decisiones); `configuracion.routes.ts`, `textos.ts`,
  contratos OpenAPI comunes, `ci.yml`; columnas del historial (el contrato no publica `mensaje_error` a propósito).
- Ambigüedades registradas:
  - **A1** — Regla 98.1.1 prohíbe leer la base de otro servicio «ni con usuario de solo lectura»; el dueño autorizó
    para L13 «(a) permisos mínimos de solo lectura por migración, o mejor mover la consulta a una vista o endpoint del
    servicio dueño». Supuesto: se toma (a), **por columna** y enumerado en `modelo.py` (como `COMPARTIDAS_LECTURA`),
    porque una vista del dueño necesita igual el GRANT de base para conservar el RLS (`security_invoker`) y una
    vista sin `security_invoker` saltea el RLS o devuelve vacío. Mover cada reporte a un endpoint del servicio dueño
    queda como deuda declarada. Confirmar con Pablo / Seguridad (regla 90.5).
  - **A2** — Columnas corregidas en las definiciones: se usan las del modelo real (`docs/entidades/*.puml` → DDL).
    Donde el reporte pedía un dato que no existe, se reemplaza por el equivalente del modelo y se registra;
    no se inventan columnas. Confirmar semántica con negocio.

## H1 — Los 10 reportes sembrados corren como `svc_auditoria`
**CA:** Dado el esquema y las semillas aplicados en Postgres real, cuando se corre cada `consulta_base` como
`svc_auditoria` con parámetros ligados con su tipo declarado, entonces las 10 devuelven un conteo sin error.
**DoD:** `scripts/verificar_reportes_sql.sh` → `10/10 OK`; `python3 scripts/generar_ddl.py` sin deriva; tests de auditoria verdes.
**Estado:** HECHO

### H1.S1 — Backend auditoria
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El marcador ignora `::tipo` | `a::date = :fecha` liga solo `fecha` | `./gradlew :servicios:auditoria:test --tests '*EjecutorDeConsulta*'` verde | HECHO |
| H1.S1.M2 | Ligado tipado según `parametros_esperados` | UUID→`UUID`, FECHA→`LocalDate`, ENTERO/DECIMAL/BOOLEANO tipados | mismo test, caso de tipos | HECHO |
| H1.S1.M3 | Solo el timeout (`57014`) es AP-CU58-04; otro error de base deja `ERROR_DE_CONSULTA <sqlstate>` y sale por el manejador común con su `trazaId` | test de CU58 con ambas ramas | `./gradlew :servicios:auditoria:test` → `FalloDeLaConsultaDelReporteTest` 2/2 (el nombre `CU*Test` lo reserva el corredor con contenedor) | HECHO |

### H1.S2 — Base (fuente: `scripts/modelo.py`, seeders JSON)
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | `LECTURA_DE_REPORTES` en `modelo.py` → GRANT USAGE + SELECT por columna a `svc_auditoria` | `03_permisos.sql` regenerado los contiene | `python3 scripts/generar_ddl.py && git diff --stat sql/` solo `03_permisos.sql` | HECHO |
| H1.S2.M2 | Definiciones con esquema calificado y columnas reales; `consulta_base` en `actualizar` | semilla regenerada | `python3 scripts/generar_semillas.py` + segunda corrida idempotente | HECHO |
| H1.S2.M3 | Verificación en Postgres real como `svc_auditoria` | 10/10 OK, y un rol sin GRANT sigue en `42501` | `scripts/verificar_reportes_sql.sh` | HECHO |

## H2 — El error real se ve en la pantalla
**CA:** Dado que la ejecución falla, cuando el servidor responde con error, entonces el formulario muestra el
mensaje traducido y el ID de petición, conserva lo cargado y permite reintentar.
**DoD:** spec verde + typecheck + `verificar_frontend.py backoffice` + capturas claro/oscuro.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Formulario muestra el ID de petición del error | texto «ID de petición» + id visible | `npx vitest run …/reportes` (o runner del proyecto) verde | HECHO |
| H2.S1.M2 | Prueba visual claro/oscuro, 3 viewports | capturas revisadas | `e2e/visual-reportes.e2e.ts` 12/12 → `.playwright/backoffice/visual/l13/` | HECHO |

## H3 — Entrega
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | PR a `dev` + REPORTE.md | PR listo para revisión | `gh api` muestra el PR | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Docker: no hay testcontainers | Los tests de integración Java contra base no corren acá | Postgres 16 local real (`pg_ctl`) con `sql/aplicar.sql` + semillas; se declara |
| GRANT cruzado (98.1.1) | Acoplamiento de esquema | Por columna, enumerado, solo lectura, RLS intacto; deuda: endpoints del dueño |

## Desvíos registrados durante la ejecución
- H1.S2.M1: hizo falta además `grupos.alta_grupo(grupo_id, creador_id)`: la política de fila de `grupos.participante`
  la lee y PostgreSQL exige el privilegio aunque otra rama del OR ya permita la fila.
- H1.S1.M3: la prueba se llama `FalloDeLaConsultaDelReporteTest` (unitaria con dobles), no `CU58*Test`.
- H2.S1.M2: nuevo `apps/backoffice/e2e/visual-reportes.e2e.ts` (archivo propio del carril, fuera de `rutas/…/reportes`).
