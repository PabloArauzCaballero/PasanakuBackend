# Plan — cada servicio publica sus envíos fallidos

- Fecha: 2026-12-30 · Repos afectados: Pasanaku · Predecesor: e10 H4.S1.M1 (rechazado el commit 8685db2bbf por leer outbox ajenos)
- Resultado observable: en Sistemas › Mensajes sin procesar se ven, uno por uno, los envíos que cada servicio no pudo entregar.
- Kill-test: un envío que falla contra Kafka aparece en la lista de su servicio, con motivo en palabras y sin cuerpo.

## Alcance
- IN: consulta única en plataforma sobre el esquema propio; una ruta por servicio; contratos, clientes, catálogos, Postman, Kong; la pantalla.
- OUT: leer esquemas ajenos (ADR-017, regla 98.1); reintentar o apartar desde la pantalla; el servidor.
- Ambigüedades registradas: ruta `/envios-fallidos/<servicio>` (una interfaz generada aparte); a confirmar en la revisión.

## H1 — Los envíos fallidos se ven sin que nadie lea la base de otro
**CA:** Dado un envío fallido de un servicio, cuando quien tiene `TABLERO_SISTEMAS_VER` abre la pantalla, entonces lo ve con identificador, tipo, fecha, intentos y motivo; si un servicio no contesta, ve los demás y cuál falta.
**DoD:** pruebas de plataforma, web, contrato y pantalla; verificadores en verde.
**Estado:** EN CURSO

### H1.S1 — Backend y pantalla
**CA:** el de H1. **DoD:** el de cada fila. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Consulta paginada del outbox propio en plataforma, motivo en palabras | orden estable, sin cuerpo ni texto del error | `gradlew :plataforma:comun-mensajeria:integrationTest --tests '*EnviosFallidos*'` (base real y Kafka) | TODO |
| H1.S1.M2 | Cada servicio publica `GET /envios-fallidos/<servicio>` | las 17 rutas responden con su esquema | `gradlew contractTest` | TODO |
| H1.S1.M3 | Autorización negativa | sin sesión 401, sin permiso 403, parámetros inválidos 400 | `gradlew webTest` | TODO |
| H1.S1.M4 | Contratos, Kong, catálogos, Postman y clientes regenerados | sin deriva | `verificar_*.py`, `generar_gateway.py --verificar` | TODO |
| H1.S1.M5 | La pantalla junta las respuestas | cargando, vacío, error y parcial | `yarn` test del backoffice | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Ruta nueva fuera del prefijo del servicio | falla ArranqueTest y Kong | declararla en `modelo.py` PREFIJOS |
