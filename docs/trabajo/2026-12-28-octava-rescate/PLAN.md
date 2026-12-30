# Plan — Octava: traer código ya escrito que nunca se unió

- Fecha: 2026-12-28 · Rama: `claude/f1-cierre-recorridos-20261227` · Predecesor: cierre de recorridos
- Resultado observable: cada bloque queda unido, adaptado y con sus pruebas en verde, con un SHA propio.
- Kill-test: una prueba del bloque sigue verde al quitar el cambio que dice probar, o no corre.

## Alcance
- IN: los commits de cada bloque, adaptados; CU-21 y «anular factura» (agregados el 2026-12-29). OUT: `e46ca84f7b`, `bd42aab4ba`.
- Ambigüedades: ninguna.

## H1 — Bloques unidos
**CA:** dada la rama, cuando se corren las suites de los módulos tocados, entonces pasan. **DoD:** salida en `evidencia/`. **Estado:** A MEDIAS

### H1.S1 — Un bloque por fila
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Cuotas (condición 182) | suites de `garantia` y `aportes` pasan | `gradlew` de ambos | HECHO · garantia y aportes en verde; dos pruebas caen sin el arreglo |
| H1.S1.M2 | Plazos de defensa en hora de La Paz | pasan | `identidad` | DESCARTADO · lo trae la sesión de ramas (471f188047 y 83fb8073d2, posteriores), a la que le asignaron CU-134 |
| H1.S1.M3 | 2dc2e23293 · kyc no contesta | ver nota | `evidencia/octava-final.txt` | HECHO · AP-CU18-21 (el 18 ya estaba usado), entregas 7.3.0 |
| H1.S1.M6 | cb34e7f5a3 · identidad no contesta | ver nota | `evidencia/octava-final.txt` | HECHO · grupos 3.22.0 |
| H1.S1.M7 | 46efe45ab4 · cobro sin cuenta | ver nota | `evidencia/octava-final.txt` | HECHO · con M8 y M9 |
| H1.S1.M8 | 2e294af43e · avisos del cobro sin cuenta | ver nota | `evidencia/revision.txt` | HECHO · AvisosDeCobroSinCuentaRepositorioTest 8/8 (antes no había corrido: la primera versión de este plan lo daba por pasado) |
| H1.S1.M9 | b9cf401a18 · lo avisado vale para ese titular | ver nota | `evidencia/octava-final.txt` | HECHO |
| H1.S1.M10 | 49d2a8dde1 · turno en proceso | ver nota | `evidencia/octava-final.txt` | HECHO · prueba de anulada: la anula otra persona (R-DES-07) |
| H1.S1.M11 | 58ee09fcfe · reclamo de quien compra (app) | ver nota | `evidencia/octava-final.txt` | HECHO · 2026-12-30: publicidad publica el reclamo y acepta la respuesta, y la app lo usa; `../2026-12-30-cien-por-ciento/compras/evidencia/recorrido_reclamo.txt` 41/41 |
| H1.S1.M12 | fcad761831 · reclamo resuelto y rechazos (app) | ver nota | `evidencia/octava-final.txt` | HECHO · 2026-12-30: `test/alianzas/reclamo_test.dart` («plata todavía apartada» y los 409 del contrato); `evidencia/cien-reclamo.txt` |
| H1.S1.M13 | 7eaded9d15 · extracto en hora de La Paz | ver nota | `evidencia/octava-final.txt` | DESCARTADO · ya está en la rama por bc2dd25b6 |
| H1.S1.M14 | bfa6ea46ba · aviso de retiro igual | ver nota | `evidencia/octava-final.txt` | HECHO |
| H1.S1.M15 | 7265a57998 · compra en duda | ver nota | `evidencia/octava-final.txt` | HECHO |
| H1.S1.M16 | cb2906999d · prueba de alarma reservada | ver nota | `evidencia/octava-final.txt` | HECHO |
| H1.S1.M17 | 2cda59d2e0 · SBOM aunque falle el escaneo | ver nota | `evidencia/octava-final.txt` | HECHO · 2026-12-30: con el escaneo «19b» en rojo (secreto sintético en un clon desechable), «19d» corre igual y produce 17 SBOM; sin la guarda `!cancelled()` se salta y no sale ninguno. Reproducido en local con los pasos leídos de `ci.yml`, no en la CI de GitHub → `evidencia/H1.S1.M17-sbom-con-escaneo-rojo.txt` |
| H1.S1.M18 | 04f173c01c · pruebas de entregas | ver nota | `evidencia/octava-final.txt` | DESCARTADO · ya está íntegro en la rama |
| H1.S1.M19 | 7557d5ce25 · axe del tablero | ver nota | `evidencia/octava-final.txt` | HECHO · 2026-12-30: `playwright test accesibilidad.e2e.ts --repeat-each=5` 5/5 sin reintentos; `apps/backoffice/e2e/accesibilidad.e2e.ts`; `evidencia/cien-axe-tablero.txt` |
| H1.S1.M20 | Retirar CU21EmitirOrdenDeCobro | ver nota | `evidencia/octava-final.txt` | DESCARTADO · decisión del dueño del 2026-12-30: se retiró la comisión por QR de la cuota, no la emisión; `CU21EmitirOrdenDeCobro.java:111` emite con comisión cero (`*Orden*` de aportes 24/24, `evidencia/cien-facturas-y-orden.txt`) |
| H1.S1.M21 | Operación «anular factura» | ver nota | `evidencia/octava-final.txt` | HECHO · 2026-12-30: ya está en `dev` (ccabce7aa1), pide Contabilidad y resuelve Dirección, apagado (`servicios/tarifas/src/main/resources/application.yml:71`); `*AnulacionDeFactura*` 7 integración y 10 web; `evidencia/cien-facturas-y-orden.txt` |

> 2026-12-29 cierre: 10 / 19 HECHO.
> 2026-12-30: 15 HECHO, 2 A MEDIAS (M17 y el hito por ella), 4 DESCARTADO. Estados vigentes en la tabla.
