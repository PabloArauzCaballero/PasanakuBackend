# Plan — La conexión de prueba ve los mismos esquemas que el servicio desplegado (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: ADR-093 (#989) y hallazgo de E14
- Resultado observable: una consulta a un nombre de otro servicio, sin calificar, falla en la prueba igual que desplegada.
- Kill-test: con `ComoElServicio.conRol("svc_erp")`, `SELECT id FROM usuario`. Si resuelve el nombre, el hueco sigue.

## Alcance
- IN: `ComoElServicio` y su prueba. OUT: las clases que toman el rol con `SET ROLE` por su cuenta.
- Ambigüedades registradas: ninguna de negocio.

## H1 — El mismo search_path
**CA:** Dado el rol de un servicio, cuando la prueba se conecta con él, entonces ve los esquemas de `ALTER ROLE`.
**DoD:** prueba dirigida y las suites de integración completas. **Estado:** HECHO

### H1.S1 — Conexión
**CA:** la ruta sale de la base, no de una copia en Java. **DoD:** la prueba. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Leer el `search_path` del rol y aplicarlo a la conexión | Lo ajeno sin calificar no existe | `:plataforma:comun-pruebas:integrationTest` → verde | HECHO |
| H1.S1.M2 | Ver si el hueco tapaba algo en dev | Se sabe servicio por servicio | `./gradlew --continue integrationTest` → rojos, si hay | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Que destape fallas en ramas sin integrar | Rojo al unir | Es lo que se busca: avisar a cada dueña |
