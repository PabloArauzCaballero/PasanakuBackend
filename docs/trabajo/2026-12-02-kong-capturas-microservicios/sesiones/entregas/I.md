# Entrega — Lote I (H4.S5.M1–M3): fronteras sin servicio nuevo

> **AVANCE: 8 / 10 — 80 %.** (microtareas de ejecución del lote; se actualiza al abrir y cerrar cada una)

- Rama: `claude/kong-i-fronteras` (desde `origin/pablo/plataforma/kong-capturas-microservicios`)
- Ejecutor: EJEC-I (sesión de nube) · Fecha: 2026-12-03
- Orden: M2 (cumplimiento) → M1 (erp) → M3 (publicidad)

## Descubrimiento (hechos con ruta)

- `cumplimiento` lee `nucleo_financiero.consumo_limite` y `cuenta_billetera` en
  `servicios/cumplimiento/.../infraestructura/LimiteRepositorio.java:84,116`. Su único consumidor de producción es
  `CU40EvaluarLimites` de `cumplimiento`, que **no tiene ruta HTTP ni consumidor** (grep de `CU40EvaluarLimites` en
  `servicios/*/src/main`: solo la clase misma). El CU-40 que sí protege el dinero es el de
  `servicios/nucleo-financiero/.../aplicacion/CU40EvaluarLimites.java`, llamado por CU10/CU11/CU12, dentro de su
  propio esquema. El `FOR UPDATE` que invoca el comentario `INVARIANTE-11 DECLARADO` **no existe** en la consulta de
  `cumplimiento` (no hay `forUpdate()`), así que pasarla a HTTP no pierde un bloqueo que hoy no se toma.
- Patrón de llamada interna con identidad de servicio: `servicios/garantia/.../infraestructura/RecaudoPorHttp.java`
  (`ClienteConCircuito` + `CredencialDeServicio`, falla cerrado) y del lado productor `@Permiso("SERVICIO_*")` +
  `IdentidadDeServicio.como(...)` (`servicios/nucleo-financiero/.../web/BilleteraController.java:202-225`).
- `organizador` ya expone `GET /organizadores/{organizadorId}/habilitacion` (`organizador.yaml:292`), que `grupos`
  usa para CU-20 (`servicios/grupos/.../clientes/HechosPorHttp.java:128`).
- `sql/00_base/03_permisos.sql:17-31,67-71`: **no hay** `GRANT` de `svc_cumplimiento`, `svc_erp` ni
  `svc_publicidad` sobre `nucleo_financiero` u `organizador`; no hay GRANT cruzado que revocar.

## Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Estado | Evidencia |
|---|---|---|---|---|---|
| I.M2.1 | Línea base de CU-40 (`cumplimiento`) ANTES del cambio | CU40Test + CU40RechazosTest en verde contra PostgreSQL real | `./gradlew :servicios:cumplimiento:integrationTest --tests '*CU40*'` | HECHO (12/12 PASS) | `evidencia/H4.S5.M2-antes.txt` |
| I.M2.2 | `nucleo-financiero`: lectura `GET /consumos-de-limite/cuentas/{cuentaId}` (contrato + controlador nuevo + consulta nueva) | 200 con nivel y consumos vigentes; 403 sin `SERVICIO_CUMPLIMIENTO`; 404 cuenta inexistente | web test + integration test de la consulta | HECHO (web 6/6, integración 3/3) | `evidencia/H4.S5.M2-productor.txt` |
| I.M2.3 | `cumplimiento`: puerto + adaptador HTTP con timeout, circuito y credencial de servicio; falla cerrado | 3 niveles: correcto, límite (consumo 0, ventana sin fila), inválido (caído, 5xx, 403, cuerpo ilegible, otra cuenta) → deniega | `./gradlew :servicios:cumplimiento:test --tests '*ConsumoDeLimites*'` | HECHO (8/8) | `evidencia/H4.S5.M2-adaptador.txt` |
| I.M2.4 | `CU40` de `cumplimiento` usa el puerto; `LimiteRepositorio` deja de leer `nucleo_financiero` | grep → 0; CU40Test/RechazosTest con el mismo resultado que I.M2.1 | grep + `integrationTest --tests '*CU40*'` | HECHO (grep 0; 12/12 sin tocar los tests; regresión cumplimiento 24+92+335 verde) | `evidencia/H4.S5.M2-despues.txt` |
| I.M2.5 | Caída del dueño de verdad | Con `nucleo-financiero` apagado, CU-40 deniega (no autoriza) | prueba con el proceso detenido | A MEDIAS — falla cerrado verificado con servidor HTTP real apagado (doble del contrato); falta con el proceso real de `nucleo-financiero` | `evidencia/H4.S5.M2-caida.txt` |
| I.M1.1 | `erp` deja de leer el libro | grep `nucleo_financiero` en `servicios/erp/src/main` → 0 | grep + tests de erp | HECHO (grep 0; erp test 5, webTest 52, integrationTest 123 en verde; CU-100/106 sin tocar sus pruebas; caída del libro → AP-CU100-06) | `evidencia/H4.S5.M1-antes.txt`, `H4.S5.M1-productor.txt`, `H4.S5.M1.txt` |
| I.M3.1 | `publicidad` CU-110 pregunta la habilitación a `organizador` por API | grep `organizador.` SQL en CU110 → 0; CU110 test verde | grep + test | HECHO (CU-110 pregunta a `organizador`; apagado → AP-CU110-05; regresión publicidad 9+21+61 verde) | `evidencia/H4.S5.M3-antes.txt`, `H4.S5.M3-productor.txt`, `H4.S5.M3.txt` |
| I.M3.2 | `publicidad` CU-112 deja el JOIN a `organizador.organizador` | grep en `CreativaRepositorio` → 0; CU112 test verde | grep + test | HECHO (R-PUB-05 con el usuario que da `organizador`; apagado → AP-CU112-05) | `evidencia/H4.S5.M3.txt` |
| I.X.1 | Auditoría: quitar marcadores y actualizar `auditoria-backend.md` | `python3 scripts/auditar_backend.py` no lista las tres | salida del script | TODO | `evidencia/H4.S5.auditoria.txt` |
| I.X.2 | Deriva modelo ↔ DDL ↔ base en verde | sin deriva | script de deriva | HECHO en base nueva (FK retirada del modelo y del sql; 7/7 columnas); en bases provistas la FK sigue → P-I-5 | `evidencia/H4.S5.deriva.txt` |

## Decisiones y ambigüedades
- (se completa al cerrar)

## No cubierto
- (se completa al cerrar)
