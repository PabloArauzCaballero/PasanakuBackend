# Reporte — L13 · Reportes del backoffice: permisos, consultas y error visible

> **AVANCE: 9 / 9 — 100 %.** Peldaño real: base `VERIFIED` contra Postgres real; servicio y pantalla `TESTED`; sin camino HTTP→servicio→base de punta a punta (sin Docker).

- Fecha: 2026-12-12 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/l13-reportes-permisos-20261212` · PR #953 → `dev`
- Peldaño por área (regla 30): **base de datos** `VERIFIED` (consultas corridas como `svc_auditoria` en PostgreSQL 16 real,
  con datos sintéticos y RLS observado) · **auditoria (Java)** `TESTED` (161/161 en `test` + `webTest`; `integrationTest`
  con Testcontainers **BLOCKED**: sin Docker) · **backoffice** `TESTED` + prueba visual con backend simulado
  (`VERIFIED_FUNCTIONAL_ONLY` no aplica: no hubo backend real detrás de la pantalla).

## Qué estaba roto (reproducido, `evidencia/01-reproduccion.txt`)
1. `svc_auditoria` no veía ninguna tabla fuera de `auditoria`/`catalogo`/`comun`: 9 de 10 reportes → `42P01`.
2. El marcador `:nombre` tomaba el `::date` de un cast como parámetro.
3. Los valores se ligaban como `varchar` → `42883 uuid = character varying`.
4. Cinco definiciones sembradas nombraban columnas que no existen (`42703`).
5. CU-58 informaba **todo** fallo de base como «la consulta tardó más de lo permitido» (AP-CU58-04) y dejaba
   `TIEMPO_EXCEDIDO` en el historial; el formulario mostraba solo el mensaje, sin ID de petición.

## Completado
| ID | Qué se logró (observable) | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `::tipo` ya no se lee como parámetro | `./gradlew :servicios:auditoria:test` | PASS `EjecutorDeConsultaTest` 7/7 · `evidencia/04` |
| H1.S1.M2 | Cada valor se liga como `CAST(? AS <tipo declarado>)`; opcional ausente → NULL tipado | ídem | PASS · `evidencia/04` |
| H1.S1.M3 | Solo `57014` es AP-CU58-04; otro error deja `ERROR_DE_CONSULTA sqlstate=…` y sale por el manejador común con `trazaId` | ídem | PASS `FalloDeLaConsultaDelReporteTest` 2/2 |
| H1.S2.M1 | `svc_auditoria` lee **por columna** solo lo que leen los reportes (`modelo.py → LECTURA_DE_REPORTES`, generado en `03_permisos.sql`) | `scripts/verificar_reportes_sql.sh` | PASS: columna no otorgada, escritura y otro `svc_*` → `42501` · `evidencia/02` |
| H1.S2.M2 | Definiciones con esquema calificado, columnas reales y `moneda` junto a cada importe; la semilla actualiza `consulta_base` y `columnas` | `psql -f 19-reportes-y-retencion.sql` ×2 | PASS: 2ª corrida `INSERT 0 0`, 10 definiciones · `evidencia/03` |
| H1.S2.M3 | Los 10 reportes corren como `svc_auditoria` | `scripts/verificar_reportes_sql.sh` | PASS 13/13; con datos sintéticos 3/3 (AUDITOR ve 1, PARTICIPANTE ve 0 por RLS) · `evidencia/02` |
| H2.S1.M1 | El formulario muestra mensaje traducido + **ID de petición** + código, sin texto crudo, y conserva lo cargado | `yarn ng test --include=…/reportes/**` | PASS 10/10; regresión 1633/1633 · `evidencia/04` |
| H2.S1.M2 | Prueba visual 3 viewports × claro/oscuro, catálogo y ejecución fallida | `yarn playwright test e2e/visual-reportes.e2e.ts` | PASS 12/12, capturas revisadas |
| H3.S1.M1 | PR a `dev` listo para revisión | `gh api repos/…/pulls/953` | PR #953 |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| `integrationTest` de auditoria (Testcontainers) | BLOQUEADO | Un entorno con Docker (CI lo tiene). Sustituido acá por Postgres 16 real con `pg_ctl`. |
| Mover cada reporte a una lectura del servicio dueño (endpoint/evento) y retirar `LECTURA_DE_REPORTES` | TODO (deuda, fuera de alcance) | Decisión de Pablo; regla 98.1.1 |

## Evidencia
- `evidencia/01-reproduccion.txt` — antes: 9/10 `42P01` como `svc_auditoria`; con search_path completo, `42703`/`42883`.
- `evidencia/02-verificar-reportes-sql.txt` — después: `RESUMEN: 13/13 OK` y `RESUMEN con datos: 3/3 OK`.
- `evidencia/03-semilla-idempotente.txt` — segunda corrida de la semilla: `INSERT 0 0`, `10|10`.
- `evidencia/04-pruebas-front-y-java.txt` — Gradle 161/161, front 10/10 y 1633/1633, typecheck, `verificar_frontend.py`, Playwright 12/12.
- `evidencia/05-deriva.txt` — regenerar `sql/` desde la fuente no deja diff; `test_generar_permisos.py` OK.

```text
$ scripts/verificar_reportes_sql.sh
reporte | ESTADO_DE_GRUPO | OK filas=0
negativo | columna no otorgada | OK denegado 42501 -> SELECT correo FROM identidad.usuario LIMIT 1
RESUMEN: 13/13 OK
con datos | AUDITOR | INCUMPLIMIENTOS_Y_SANCIONES | OK filas=1
con datos | PARTICIPANTE | INCUMPLIMIENTOS_Y_SANCIONES | OK filas=0
RESUMEN con datos: 3/3 OK (AUDITOR ve 1 y 1, PARTICIPANTE ve 0 por RLS)
```
- Artifact de capturas: no subido. Las 12 capturas están en `.playwright/backoffice/visual/l13/` (gitignored, como pide
  el carril) y se regeneran con `yarn playwright test e2e/visual-reportes.e2e.ts`. No se adjuntaron al PR: la API
  disponible no sube imágenes.

## No cubierto
- **El camino HTTP completo** (backoffice → gateway → `auditoria` → Postgres) no se ejercitó: no hay servicio corriendo ni Docker.
  La base se verificó con el mismo ligado que usa `EjecutorDeConsulta`, replicado en SQL; si Java y el script divergen,
  el script no lo detecta.
- Que `ManejadorGlobalDeErrores` responda a un `42501`/`42P01` con un código propio o con `AP-INT-01`: no se ejercitó.
  En ambos casos lleva `trazaId`.
- Con datos se probaron 2 de 10 reportes (CONCILIACION_DIARIA, INCUMPLIMIENTOS_Y_SANCIONES); los otros 8 solo corrieron
  sin error sobre tablas vacías.
- `programacion_reporte` (corridas automáticas) no se tocó ni se ejercitó.
- Prueba visual con backend **simulado** (`page.route`); lector de pantalla no probado.

## Desvíos del plan
- Hizo falta `SELECT (grupo_id, creador_id)` sobre `grupos.alta_grupo`: la política de fila de `grupos.participante` lo lee.
- La prueba de CU-58 se llama `FalloDeLaConsultaDelReporteTest`: el patrón `CU*Test` está reservado al corredor con contenedor.
- Archivo nuevo fuera de `rutas/configuracion/reportes/**`: `apps/backoffice/e2e/visual-reportes.e2e.ts` (solo de este carril).
- Archivos compartidos tocados: **ninguno** de los listados (`configuracion.routes.ts`, `textos.ts`, OpenAPI, `ci.yml`).
  Sí `scripts/modelo.py`, `scripts/generar_ddl.py` y `sql/00_base/03_permisos.sql` (generado), que son la fuente de los GRANT.

## Riesgos residuales
- **GRANT entre esquemas (regla 98.1.1).** Es una excepción enumerada, de solo lectura y por columna, con el RLS vigente,
  pero acopla `auditoria` a las columnas de otros 7 esquemas: si un servicio renombra una columna de la lista, el
  `aplicar.sql` se corta en ese GRANT (falla ruidosa, no silenciosa; no lo comprobé).
- `OPERACIONES_SOSPECHOSAS` y `ESTADO_DE_GRUPO` devuelven identificadores de persona (`usuario_id`, `codigo_publico`);
  ya era así antes. Lo primero queda marcado como sensible con justificación obligatoria.
- En el móvil, la etiqueta «Configuración» queda bajo la cabecera y la segunda pestaña se corta; en la tablet, el chip
  de sensibilidad se recorta en la tabla. Ya pasaba antes y no es de este carril.

## Decisiones y ambigüedades
- **A1 (confirmar con Pablo / Seguridad):** opción (a), permisos mínimos por migración. No se usaron vistas: una vista
  con `security_invoker` necesita el mismo GRANT de base, y una sin él saltea el RLS (o, con `FORCE`, devuelve vacío).
- **A2 (confirmar con negocio):** columnas reemplazadas por su equivalente real: `monto_total`→`monto_esperado` (estado del
  grupo), `monto_total`→`saldo_pendiente` (exposición en mora, ahora agrupada también por `moneda`),
  `numero_turno`→`turno.orden_asignado`, `titular_usuario_id`→`cuenta_billetera.usuario_id`,
  `registrado_en/saldo_posterior/glosa`→`fecha/saldo_resultante/descripcion` (fondo), `monto_usd`→`monto_equivalente_usd`,
  `incluido_en_reporte`→`reporte_regulatorio_id IS NOT NULL`. Se agregó `moneda` donde había un importe (regla 91.1.2).
- Datos de prueba: todos sintéticos (UUID fijos, «BANCO SINTETICO», `SINT-L13-0001`) y revertidos con `ROLLBACK`.
