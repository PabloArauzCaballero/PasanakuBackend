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
| H1.S1.M11 | 58ee09fcfe · reclamo de quien compra (app) | ver nota | `evidencia/octava-final.txt` | BLOQUEADO · el servidor no publica `reclamo` en la compra ni `POST /publicidad/compras/{id}/reclamo/respuesta`; traerlo era una fachada. Contrato y doble ya declarados en el commit de origen. Destraba: publicidad |
| H1.S1.M12 | fcad761831 · reclamo resuelto y rechazos (app) | ver nota | `evidencia/octava-final.txt` | BLOQUEADO · depende de M11 |
| H1.S1.M13 | 7eaded9d15 · extracto en hora de La Paz | ver nota | `evidencia/octava-final.txt` | DESCARTADO · ya está en la rama por bc2dd25b6 |
| H1.S1.M14 | bfa6ea46ba · aviso de retiro igual | ver nota | `evidencia/octava-final.txt` | HECHO |
| H1.S1.M15 | 7265a57998 · compra en duda | ver nota | `evidencia/octava-final.txt` | HECHO |
| H1.S1.M16 | cb2906999d · prueba de alarma reservada | ver nota | `evidencia/octava-final.txt` | HECHO |
| H1.S1.M17 | 2cda59d2e0 · SBOM aunque falle el escaneo | ver nota | `evidencia/octava-final.txt` | A MEDIAS · cambio de ci.yml; solo se comprueba corriendo la CI |
| H1.S1.M18 | 04f173c01c · pruebas de entregas | ver nota | `evidencia/octava-final.txt` | DESCARTADO · ya está íntegro en la rama |
| H1.S1.M19 | 7557d5ce25 · axe del tablero | ver nota | `evidencia/octava-final.txt` | A MEDIAS · e2e con navegador sin correr |
| H1.S1.M20 | Retirar CU21EmitirOrdenDeCobro | ver nota | `evidencia/octava-final.txt` | BLOQUEADO · DECISION_REQUIRED: borra la única emisión de orden QR que CU-21 todavía describe y unas 18 pruebas de su comisión. Sin tocar |
| H1.S1.M21 | Operación «anular factura» | ver nota | `evidencia/octava-final.txt` | BLOQUEADO · DECISION_REQUIRED: quién propone y aprueba, plazo y registro ante el SIN. Sin tocar |

> 2026-12-29 cierre: 10 / 19 HECHO. Estados vigentes en la tabla y en REPORTE.md.
