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
**Estado:** HECHO

### H1.S1 — Backend y pantalla
**CA:** el de H1. **DoD:** el de cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Consulta paginada del outbox propio en plataforma, motivo en palabras | orden estable, sin cuerpo ni texto del error | `gradlew :plataforma:comun-mensajeria:integrationTest --tests '*EnviosFallidos*'` (base real y Kafka) | HECHO |
| H1.S1.M2 | Cada servicio publica `GET /envios-fallidos/<servicio>` | las 17 rutas responden con su esquema | `gradlew contractTest` | HECHO |
| H1.S1.M3 | Autorización negativa | sin sesión 401, sin permiso 403, parámetros inválidos 400 | `gradlew webTest` | HECHO |
| H1.S1.M4 | Contratos, Kong, catálogos, Postman y clientes regenerados | sin deriva | `verificar_*.py`, `generar_gateway.py --verificar` | HECHO |
| H1.S1.M5 | La pantalla junta las respuestas | cargando, vacío, error y parcial | `yarn` test del backoffice | HECHO |
| H1.S1.M6 | Matriz web de cada controlador (lo exige `verificar_pruebas_web.py`) | 17 servicios con 200, 401, 403 y 400 | `gradlew webTest` y el verificador | HECHO |
| H1.S1.M7 | Cada servicio probado con su rol real (lo exige `verificar_rol_real.py`) | lee su outbox y el ajeno se rechaza | `gradlew integrationTest --tests '*EnviosFallidosRepositorioTest'` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Ruta nueva fuera del prefijo del servicio | falla ArranqueTest y Kong | declararla en `modelo.py` PREFIJOS |
