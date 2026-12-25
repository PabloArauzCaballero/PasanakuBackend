# Plan — Lo que contesta otro servicio no le llega a la persona ni al log

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`plataforma/comun-web`) · Predecesor: condición 183
- Resultado observable: si un servicio del que dependemos contesta 5xx, la persona recibe un 503 con texto fijo, código `AP-CU00-03` y `Retry-After`; nunca el nombre del servicio, su estado ni su cuerpo.
- Kill-test: un dependido que contesta 500 con un dato en el cuerpo y buscar ese dato en la respuesta y en el log.

## Alcance
- IN: `ClienteDeServicio`, `ClienteConCircuito`, una clase nueva para el registro, y sus pruebas.
- OUT: «no contestó», circuito abierto y 4xx siguen devolviendo vacío (cambiarlo toca a unos treinta adaptadores: PRODUCCIÓN); contratos OpenAPI; adaptadores con cliente propio.
- Ambigüedades registradas: `Retry-After` de 30 s, el valor más usado en los servicios. Confirmar con R2 y R4.

## Quién distingue hoy ese 422 (revisado antes de cambiar)
| Dónde | Qué hace | ¿Se rompe? |
|---|---|---|
| `identidad/GruposPorHttp`, `transparencia/GruposPorHttp` e `IdentidadPorHttp` | `catch (ErrorDeDominio …)` → «no» | No: `ServicioNoDisponible` es un `ErrorDeDominio` |
| `nucleo/HechosPorHttp` (saldo comprometido, obligaciones), `RecaudoDelDiaPorHttp`, adaptadores de `aportes`, `entregas`, `garantia`, `organizador` | `catch (RuntimeException)` | No |
| `nucleo/HechosPorHttp` (alias, grupo activo), `transparencia/PaquetePorHttp`, `grupos/HechosPorHttp` | lo dejan salir | Pasan de 422 a 503, que es lo buscado |
| Consumidores de Kafka | reintentan ante cualquier excepción que no sea `IllegalArgumentException` | No |
| Entre servicios: 422 leído como rechazo | `publicidad/BilleteraPorHttp`, `kyc/IdentidadPorHttp`, `identidad/KycPorHttp`, `publicidad/AccesosDeIdentidadPorHttp` | No: un 503 lo leen como «no disponible», que es lo correcto |
| App, portal, web, backoffice | ninguno compara `AP-DOM-01` en su código | No: tienen texto propio para 503 |
| `grupos` (etapa mínima) | lanza su propio `ErrorDeDominio` 422 si transparencia no contesta | No cambia |

## Quién manda un POST por este camino (pedido de R4)
| Quién | Qué pide | ¿Escribe? | ¿Lleva clave? |
|---|---|---|---|
| `aportes/ComisionDePasanakuPorHttp` | cotización a `tarifas` | sí | sí, `claveParaTarifas`; además atrapa el error y contesta `AP-CU21-12` |
| `grupos/HechosPorHttp` | si un contacto está en la lista de supresión | no | no hace falta |
| `nucleo/HechosPorHttp` | de quién es un alias | no | no hace falta |

Ninguno mueve plata. Los que sí (`publicidad/BilleteraPorHttp`, `inversiones/LibroPorHttp`) usan `ejecutar` o un cliente propio, que no cambian, y mandan clave.

## H1 — La respuesta ajena se queda adentro
**CA:** Dado un dependido que contesta 4xx o 5xx con cualquier cuerpo, cuando la persona pide algo, entonces ni su respuesta ni el log contienen ese cuerpo.
**DoD:** pruebas de `comun-web`, `testClasses`, `contractTest`, `testBarrido` y suites de los servicios que lo usan.
**Estado:** A MEDIAS

### H1.S1 — Clientes comunes
**CA:** los dos clientes responden igual ante un 5xx.
**DoD:** `./gradlew :plataforma:comun-web:test`
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | 5xx → `ServicioNoDisponible` con texto fijo | 503, `AP-CU00-03`, `Retry-After` | `./gradlew :plataforma:comun-web:test` → verde | HECHO |
| H1.S1.M2 | El log lleva destino, estado y código `AP-…` | El cuerpo no aparece, tampoco en la pila | la misma → verde | HECHO |
| H1.S1.M3 | Cuatro cuerpos: dato inventado, vacío, HTML y muy largo | Todos en 4xx y 5xx | la misma → verde | HECHO |
| H1.S1.M5 | Un 200 ilegible sale igual que un 5xx (pedido de R4) | nada de lo recibido en la salida ni en el log | la misma → verde | HECHO |
| H1.S1.M6 | El circuito se recupera solo (pedido de R4) | la ruta sana vuelve pasada la espera | la misma → verde | HECHO |
| H1.S1.M4 | Lo que usa el cliente sigue verde | Sin fallas nuevas | `testClasses`, `contractTest`, `testBarrido`, suites → verde | A MEDIAS |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Un 503 cuenta para el circuito de quien llama; el 422 no contaba | Una caída puede abrir el circuito hacia el servicio intermedio | Declarado a R2 y R4 |
