# Plan — Los grupos nuevos vuelven a sellar su historia (E10)

- Fecha: 2026-12-25 · Servicios: `transparencia`, `nucleo-financiero` (una lectura nueva) · Predecesor: hallazgo P1 de T2
- Resultado observable: al recaudarse el primer período de un grupo, aparece su primer bloque y la cadena se verifica.
- Kill-test: un grupo sin bloques, el núcleo real y el aviso de período recaudado: hoy da `AP-CU72-05` y cero bloques.

## Hechos
- Sin bloque previo, `CU72SellarAlRecaudarseElPeriodo` pide desde 1970; `ConsultarHechosDelGrupo` (núcleo) y `ConsultarExcepcionesDelGrupo` (aportes) no aceptan más de 366 días.
- `HechosDelMayorPorHttp` convierte cualquier 4xx en «no contestó», y sale como 503 «reintentá».
- Las pruebas usaban servidores dobles que aceptan cualquier ventana.
- La fecha de un asiento es el reloj del núcleo al registrarlo (`CU24RegistrarAsiento`): no hay asientos con fecha anterior al registro.
- El sello ordena los hechos por número de asiento; la verificación, por fecha y después por id del registro.

## Alcance
- IN: lo de arriba, el procedimiento para la cola muerta y sus pruebas.
- OUT: el tope del núcleo y el de aportes (no se tocan), los consumidores (E12), el servidor de TEST.
- Decisión: el inicio lo da el mayor (fecha del primer asiento) y no `grupos` (creación). Es la respuesta exacta a «desde cuándo hay algo que sellar», no deja afuera ningún asiento por diferencia de relojes y no suma otro servicio al que esperar.

## H1 — Un grupo nuevo se sella
**CA:** Dado un grupo sin bloques, cuando se recauda un período, entonces queda un bloque con todos sus asientos y la cadena verifica.
**DoD:** prueba con los procesos reales de núcleo y aportes, PostgreSQL real y `svc_*`; suites de los dos servicios.
**Estado:** HECHO

### H1.S1 — Ventana y tramos
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir en rojo contra el núcleo real | Falla con `AP-CU72-05` | `integrationTest` | HECHO |
| H1.S1.M2 | El núcleo dice la fecha del primer asiento | 200 con fecha, sin asientos vacío, otra identidad 403 | pacto, web y repositorio | HECHO |
| H1.S1.M3 | Ventana en tramos contiguos de hasta 366 días, un solo bloque | Más de un año: todos los asientos, una vez cada uno | prueba con el núcleo real | HECHO |
| H1.S1.M4 | Repetido y dos a la vez | Un bloque por hecho, sin asientos repetidos | prueba con el núcleo real | HECHO |
| H1.S1.M5 | Lo sellado se verifica, aun con asientos del mismo instante | `CU73` da íntegra | prueba | HECHO |

### H1.S2 — Errores y recuperación
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Un pedido rechazado se dice como tal y no se reintenta | 4xx del dueño: 422 con su código y directo a la cola muerta | prueba con Kafka | HECHO |
| H1.S2.M3 | Un asiento que llega tarde, un aviso con fecha futura y un sello a mano no dejan asientos afuera ni repetidos (revisión previa de R3) | Cada asiento queda en un solo bloque | `SelloTardioResilienciaTest` | HECHO |
| H1.S2.M4 | Un control diario encuentra asientos sin bloque en cualquier grupo, también cerrado o nunca sellado | Los cuenta en una métrica y un WARN; si no pudo preguntar, no dice «cero» | `ControlDeAsientosSinSellarResilienciaTest`, `ControlDiarioDelSelloTest` | HECHO |
| H1.S2.M5 | El aviso que pierde contra otro termina bien, sin ir a la cola muerta | Dos avisos a la vez con Kafka real: cero en las dos colas | `SelloDesdeLaColaMuertaResilienciaTest` | HECHO |
| H1.S2.M6 | A mano, un hecho del mayor lleva su asiento; un bloque viejo sigue verificando | 422 sin él; íntegra | `SellarCadenaWebTest`, `SelloTardioResilienciaTest` | HECHO |
| H1.S2.M2 | Los eventos que ya cayeron se reprocesan sin repetir bloques, con procedimiento escrito | Reproceso dos veces: un bloque | prueba y runbook | HECHO |

## H2 — La cadena real de #1048, con y sin este cambio
**CA:** Dado el recorrido real con los 17 servicios, cuando se cobra cada período, entonces ningún aviso cae en la cola de fallidos, y los que cayeron antes se recuperan sin repetir un sello.
**DoD:** el mismo recorrido sobre `517d9e5c5` solo y con este cambio encima; causa leída en la cola y en el núcleo; reproceso dos veces.
**Estado:** HECHO

### H2.S1 — Recorrido y reproceso
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Reproducir la caída y leer la causa | Consumidor y código del rechazo, con el mismo instante en los dos servicios | cabeceras de la cola y registro del núcleo | HECHO |
| H2.S1.M2 | Desplegar encima, con los mismos datos, y reprocesar dos veces | Primera: sellados; segunda: base idéntica | runbook | HECHO |
| H2.S1.M3 | Recorrido nuevo sin ninguna caída, también con la configuración de TEST | Cero avisos nuevos en la cola | `ciclo_central_recorrido.py` | HECHO |
| H2.S1.M4 | El comando del procedimiento arranca | Sale 0 y no abre puertos | `docker compose run` | HECHO |
| H2.S1.M5 | El primer aviso de un grupo que sale antes que su primer asiento también sella | No va a la cola; sin ningún asiento, sí | `SelloTardioResilienciaTest` | HECHO |
| H2.S1.M6 | El procedimiento, literal, en cada servicio que tiene cola muerta (condición de TEST) | Los doce terminan solos y republican | `reprocesar-cola-muerta.sh` | HECHO |
