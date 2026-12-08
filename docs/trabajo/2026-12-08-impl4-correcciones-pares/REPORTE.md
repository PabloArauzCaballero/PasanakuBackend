> **AVANCE: 10 / 70 — 14,3 %.** (`python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-11-21-plan-correcciones/PLAN.md`; ninguna fila par pasó a HECHO en esta sesión, ver A medias.)

# Reporte — impl4 correcciones, hitos pares (H2)

- Fecha: 2026-12-08 · Plan: [PLAN.md del plan de correcciones](../2026-11-21-plan-correcciones/PLAN.md) · Rama: `claude/impl4-correcciones-pares-20261208` (sobre #785)
- Peldaño de evidencia alcanzado: `TESTED` en garantia, entregas, aportes, grupos e identidad (integrationTest contra PostgreSQL 16 real en Docker); el esquema tocado llegó a `RUNS`/`TESTED` con DDL x2, semillas x2 y humo. No hay `VERIFIED` (no se ejercitó el camino de usuario ni TEST).
- Alcance: solo hitos pares. H4 no tiene filas propias en el plan (remite a los anexos) y no existe H6. Filas en alcance: H2.S1.M1, M3, M4, M5, M6, M7, M8, M9. Los hitos impares no se tocaron.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| (sin fila HECHO nueva) | Los `integrationTest` que esperaban Docker corrieron: garantia 135, entregas 228, aportes 272, grupos 384, identidad 349, 0 fallos | `./gradlew :servicios:<s>:integrationTest` | PASS, `evidencia/F2/H2-integracion-garantia.txt` |
| (parte de H2.S1.M5) | Retiradas del modelo `requiere_avalista` y `exige_aval_previo` (D13) | `generar_ddl.py`, `aplicar.sql` x2, semillas x2, humo, consulta de columnas = 0 | PASS, `evidencia/F2/M5-aval-columnas-vecinas.txt` |

## A medias
### H2.S1.M1 — respaldo empresarial
- Qué anda: sin `CU23*Respaldo*` ni `cubiertoEmpresa`; integrationTest de garantia y entregas en verde.
- Qué no anda: las 6 rutas `/garantia/respaldo/*` siguen en `garantia.yaml` como 410; escenarios `h14` de `despliegue/ensayos/integracion` conservan la cobertura empresarial vieja.
- Qué falta exactamente: fecha de retiro de las rutas 410 (96.4), reescribir `h14.py` (líneas ~94, 296-335) y `postman/coleccion/*`, `yarn typecheck` del backoffice.
- Dónde quedó: esta rama, compila.

### H2.S1.M3 — esquema del respaldo
- Qué anda: tablas, columnas y reglas fuera; integrationTest en verde.
- Qué no anda: cuentas 9.x siguen porque el recargo por mora las usa (`DestinoDelCobro.FONDO_GARANTIA`).
- Qué falta exactamente: el reemplazo del recargo (H3.S3.M4, hito impar, otra sesión), consulta de asientos 9.x en TEST (la corre Pablo), contra-asiento si hay.
- Dónde quedó: esta rama, compila.

### H2.S1.M4 — contratos y clientes
- Qué anda: `verificar_contratos_limites.py` exit 0; mock del catálogo sin FK a tablas retiradas.
- Qué no anda: `RespaldoApi` sigue en `clientes/dart/garantia` (las rutas 410 siguen en el contrato).
- Qué falta exactamente: retirar las rutas con versión nueva, regenerar clientes, `flutter analyze` y `yarn typecheck` (no hay `flutter` ni clientes angular en esta máquina).
- Dónde quedó: esta rama.

### H2.S1.M5 — aval entre participantes
- Qué anda: modelo, DDL, semillas, código y pruebas sin el aval ni sus columnas vecinas; integrationTest garantia 135 / grupos 384.
- Qué no anda: columnas aún físicas en bases ya desplegadas; bóveda `docs/Modelos` sin regenerar; valores históricos de CHECK conservados a propósito.
- Qué falta exactamente: `DROP COLUMN` en TEST/producción con respaldo verificado (lo aplica Pablo), regenerar bóveda.
- Dónde quedó: esta rama, compila.

### H2.S1.M7 — comprobante y canales manuales
- Qué anda: tabla `comprobante_manual` fuera; integrationTest de aportes 272 en verde.
- Qué no anda: `pago.es_manual`, estados `REPORTADO_POR_USUARIO`/`EN_VERIFICACION`, `cobrarAporte` vivo.
- Qué falta exactamente: retirar `cobrarAporte` (410) cuando la app desplegada deje de llamarlo (decisión de Pablo del 2026-11-23, sin cambios). Los 7 canales no se tocan (D17).
- Dónde quedó: esta rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M6 | BLOQUEADO (`DECISION_REQUIRED`) | Decisión de Pablo: eliminar el rol de organizador o solo el profesional. No está en DECISIONES.md. |
| H2.S1.M8 | TODO | Necesita F1.S2.M1 y las rutas de F3 (entrega, fondeo y desembolso automáticos): hitos impares, otra sesión. |
| H2.S1.M9 | TODO | Necesita el modelo A de F3 (H3.S3, hito impar); el fondo viejo lo usa el recargo por mora hoy. |

## Evidencia
- `docs/trabajo/2026-11-21-plan-correcciones/evidencia/F2/H2-integracion-garantia.txt`
- `docs/trabajo/2026-11-21-plan-correcciones/evidencia/F2/M5-aval-columnas-vecinas.txt`

## No cubierto
Corrida en TEST, DROP real de columnas, clientes generados (Dart/Angular), `flutter analyze`, typecheck y tests del backoffice, bóveda, escenarios `h14`. Sin prueba visual: no hubo cambio de UI. Sin caída de dependencias (regla 98.8): no hubo cambio de contrato entre servicios.

## Desvíos del plan
Ninguna fila cambió de estado a HECHO: cada DoD tiene una parte que exige TEST, clientes generados o el hito impar.

## Riesgos residuales
Bases ya desplegadas conservan las dos columnas hasta el DROP; son `NOT NULL DEFAULT FALSE`, así que el código nuevo convive con ellas.

## Decisiones y ambigüedades
- D13 (aval retirado) aplicado a las dos columnas vecinas; D17 respetada (canales intactos).
- Supuesto: los valores históricos de CHECK no se retiran por ser filas append-only (a confirmar con Pablo).
- Docker: `dockerd` levantado en la sesión; contenedor `pg-it` (PostgreSQL 16 sintético) bajado al cerrar.
