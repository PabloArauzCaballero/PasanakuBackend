# Plan — Implementar D5, D6, D7 y D9 (decisiones de Pablo 2026-12-08)

- Fecha: 2026-12-08 · Repos afectados: este · Predecesor: `docs/trabajo/2026-12-08-decisiones-pablo/DECISIONES.md` (rama `origin/pablo/plataforma/decisiones-20261208`)
- Resultado observable: (D5) un retiro del socio sin segundo factor es rechazado por el servidor, sea cual sea el monto; (D6) los 20 roles internos de AtlasBackend existen en el catálogo; (D7) una solicitud de ingreso sin respuesta a las 48 h aparece en `GET /grupos/solicitudes-escaladas` y en la bandeja del backoffice; (D9) toda lectura de datos sensibles queda en la bitácora de lectura escrita por el servidor, sin contenido sensible.
- Kill-test: retiro de 0.01 BOB sin `evidenciaMfa` → si el servidor lo acepta, D5 no está hecho.
- Plan propio: no se editan los PLAN.md de origen; cada microtarea cita la fila que cierra.

## Alcance
- IN: `servicios/nucleo-financiero` (tests de D5), `apps/portal-socios` (solo verificación de D5), `infra/seeders/minimos/10-roles-y-permisos.json` + `sql/60_semillas` (generado), `docs/entidades/02_grupos_turnos.puml` + todo lo que genere `scripts/generar_*.py`, `servicios/grupos` (D7), `apps/backoffice` (bandeja D7), `servicios/identidad`/lectura sensible (D9).
- OUT: otros PLAN.md, despliegues, servidores, merges, cambios de reglas de negocio de otras decisiones.
- Ambigüedades registradas:
  1. D6 — La referencia del reparto está en `docs/trabajo/2026-10-18-backoffice-como-atlas/evidencia/atlas-roles-y-permisos.md` y usa códigos de permiso de Atlas (`workflows.read`…), que no tienen equivalente 1:1 en el catálogo de permisos de Pasanaku. Mapearlos sería inventar relaciones (regla 97.5.2). Supuesto: se siembran los roles faltantes SIN permisos nuevos (denegar por omisión) y se declara qué falta definir. Confirmar con Pablo / Seguridad.
  2. D6 — Varios roles de Atlas se solapan con roles propios (`COMPLIANCE_MANAGER` ≈ `OFICIAL_CUMPLIMIENTO`, etc.). Supuesto: conviven; no se fusionan.
  3. D7 — «Escalan al backoffice»: supuesto, la solicitud sigue `PENDIENTE` y gana una marca de escalamiento (no pasa a `EXPIRADA`); la resuelve quien tenga el permiso de resolver solicitudes en backoffice.

## H1 — D5: retiro del socio con step-up en todos los retiros
**CA:** Dado un ADMIN del socio, cuando pide un retiro sin evidencia de segundo factor (de cualquier monto), entonces el servidor responde 422 `AP-CU11-02` y no se crea orden ni retención.
**DoD:** tests dirigidos de `nucleo-financiero` en verde (salida pegada) · portal verificado.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado | Cierra (fila de origen) |
|---|---|---|---|---|---|
| H1.S1.M1 | Test negativo: retiro de monto mínimo (bajo el umbral de dos firmas) sin evidencia → 422 AP-CU11-02, y con evidencia vacía igual | falla si el servidor acepta | `./gradlew :servicios:nucleo-financiero:test --tests '*CU149RetiroRechazosTest'` → verde | HECHO | DECISIONES D5 · portal del socio (step-up v3) |
| H1.S2.M1 | Verificar que la pantalla Retirar del portal siempre pide el segundo factor (sin condición por monto) | no hay rama sin step-up en el front | vitest de `apps/portal-socios` de retirar → verde | HECHO | DECISIONES D5 |

## H2 — D6: 20 roles internos de Atlas
**CA:** Dado el catálogo sembrado, cuando se consulta `rol`, entonces están los 20 códigos de Atlas y los que no tienen permisos definidos están declarados.
**DoD:** `python3 scripts/generar_semillas.py` dos veces sin diferencias · prueba de base con los 20 códigos.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado | Cierra |
|---|---|---|---|---|---|
| H2.S1.M1 | Agregar al JSON de mínimos los roles de Atlas que faltan | los 20 códigos presentes | contar códigos en el SQL generado = 20 | HECHO | acceso-por-correo-y-backoffice H5.S1.M1 |
| H2.S1.M2 | Segunda corrida del generador sin cambios + prueba contra Postgres real | 0 diferencias; 20 filas | `generar_semillas.py` ×2 + `psql` | HECHO | idem |
| H2.S1.M3 | Documentar permisos pendientes por rol (evidencia) | lista en `evidencia/` | archivo existe | HECHO | idem |

## H3 — D7: solicitudes de ingreso sin respuesta escalan a las 48 h
**CA:** Dado una solicitud `PENDIENTE` con 48 h o más, cuando corre el trabajo programado (dos veces), entonces queda escalada una sola vez y aparece en `GET /grupos/solicitudes-escaladas`; con menos de 48 h no aparece.
**DoD:** tests de `grupos` en verde, deriva verificada, bandeja del backoffice con sus estados.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado | Cierra |
|---|---|---|---|---|---|
| H3.S1.M1 | Modelo: fecha de escalamiento (puml) + regenerar DDL/derivados | columna en DDL generado | `generar_ddl.py` + diff solo esperado | HECHO | backoffice-carril-a H7.S4.M1 |
| H3.S1.M2 | Deriva modelo↔DDL↔base verificada | sin deriva | salida del verificador | HECHO | idem |
| H3.S2.M1 | Trabajo programado idempotente que escala | 2 corridas → 1 escalamiento | test de integración | HECHO | idem |
| H3.S3.M1 | `GET /grupos/solicitudes-escaladas` con permiso y matriz negativa | 401/403/200 | test web | HECHO | idem |
| H3.S4.M1 | Bandeja del backoffice (4 estados) | cargando/datos/vacío/error | vitest | HECHO | idem |

## H4 — D9: bitácora de lecturas sensibles desde el servidor
**CA:** Dado un operador que lee datos sensibles, cuando la lectura se sirve, entonces el servidor deja el rastro en `registro_acceso_datos` (tabla distinta de la bitácora de escritura) sin el contenido leído; el front no es fuente de la auditoría.
**DoD:** tests dirigidos en verde.
**Estado:** TODO

| ID | Microtarea | CA | DoD | Estado | Cierra |
|---|---|---|---|---|---|
| H4.S1.M1 | Inventario de lecturas sensibles y cuáles ya registran (descubrimiento) | tabla en evidencia | archivo | HECHO | backoffice-carril-a H7.S5.M1 |
| H4.S1.M2 | Test: el rastro no contiene el dato leído y está separado de la bitácora de escritura | verde | `gradlew :servicios:identidad:test --tests …` | HECHO | idem |
| H4.S1.M3 | Cubrir la lectura sensible que no registra (si el inventario encuentra una) y descartar `POST /extraccion/accesos` del front | decisión aplicada | test + vitest | HECHO | idem |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker/Testcontainers lento | tests lentos | un build a la vez, tests dirigidos |
| Mapeo de permisos Atlas→Pasanaku inexistente | roles sin permisos | declarado, no inventado |
