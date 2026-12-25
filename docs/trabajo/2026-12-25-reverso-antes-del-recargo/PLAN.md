# Plan — El fondo de garantía queda con plata ya devuelta si el reverso llega antes que el recargo

- Fecha: 2026-12-25 · Repo: PasanakuBackend · Rama: `claude/e6-observabilidad-proveedores-20261225-h4` · Predecesor: ninguno
- Resultado observable: el saldo del fondo es el mismo sin importar en qué orden lleguen el recargo y su reverso.
- Kill-test: procesar primero el reverso y después el recargo de Bs 25 sobre un fondo de 200; hoy queda en 225.

## Alcance
- IN: `servicios/garantia` (`IngresoAlFondo`, su repositorio, el consumidor de reversos y sus pruebas), una tabla nueva por el modelo, un
  diagnóstico de solo lectura, y la lista de otros consumidores con la misma forma.
- OUT: corregir datos, arreglar otros consumidores, `application.yml` de garantía (lo toca E12), `nucleo-financiero`.

## Hechos (con ruta)
| Hecho | Dónde |
|---|---|
| Sin recargo anotado, el reverso devuelve `NO_ES_DEL_FONDO` y no deja rastro | `IngresoAlFondo.revertir` |
| Son dos temas de Kafka con dos grupos de consumo: no hay orden entre ellos | `ConsumidorDeReversosKafka`, `ConsumidorDeAportesAplicadosKafka` |
| El reverso trae `origenTipo`; el de un recargo vale `OBLIGACION_APORTE`, igual que el de una cuota | `EventosDelReverso`, `ConsumoDeAportes.ORIGEN_TRANSACCION` |
| Un recargo puede tardar mucho: si el grupo no tiene fondo, espera en reproceso | `IngresoAlFondo.anotar` |
| El patrón de la casa para serializar por una clave es `pg_advisory_xact_lock` | `AccesoRepositorio`, `CanalPushRepositorio` |

## Fuentes
| Fuente | Qué cambió |
|---|---|
| [Kafka, Design](https://kafka.apache.org/documentation/#semantics): el orden se garantiza dentro de una partición | El consumidor no supone orden entre temas |
| [PostgreSQL 16, Advisory Locks](https://www.postgresql.org/docs/16/explicit-locking.html#ADVISORY-LOCKS): se sueltan al terminar la transacción | El candado va antes de leer y dura hasta el commit |

## Decisiones
| Decisión | Por qué |
|---|---|
| Tabla `reverso_sin_recargo`, de solo inserción | Es la constancia de lo recibido; que se aplicó se ve en el movimiento del fondo, sin segunda verdad |
| Se guarda solo si `origenTipo` es `OBLIGACION_APORTE` o falta | Los demás no pueden ser del fondo; si el campo falta se guarda, porque perderlo es perder dinero |
| **Retención: la de `movimiento_fondo`; no se purga** | Borrar una fila reabre el error si el recargo se reprocesa tarde. Solo tiene identificadores, y un reverso de aporte es un acto manual y poco frecuente |

## H1 — Cualquier orden da el mismo saldo
**CA:** Dado un recargo y su reverso, cuando llegan en cualquier orden, repetidos o a la vez, entonces el fondo queda igual, con sus dos movimientos.
**DoD:** pruebas contra PostgreSQL con `svc_garantia`, que fallan sin el arreglo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reproducir el error | El orden invertido deja 225 | prueba en rojo | HECHO |
| H1.S1.M2 | Tabla por el modelo, con RLS y permisos mínimos | Deriva en verde; el rol no edita ni borra | `generar_ddl.py` + humo | HECHO |
| H1.S1.M3 | Guardar y resolver en la misma transacción | Orden invertido deja 200 y dos movimientos | `CU29ReversoAntesDelRecargoTest` | HECHO |
| H1.S1.M4 | Serializar por transacción original | El cruce forzado en los dos sentidos deja 200; sin el candado deja 225 | `CUReversoYRecargoALaVezTest` | HECHO |
| H1.S1.M5 | Duplicados, otra moneda y grupo sin fondo | Sin doble efecto | ídem | HECHO |

## H2 — Lo ya ocurrido y lo parecido
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Consulta que detecta fondos afectados | Encuentra uno sembrado y no marca los sanos | consulta corrida | HECHO |
| H2.S1.M2 | Otros consumidores con la misma forma | Lista con ruta y motivo | lectura | HECHO |
| H2.S1.M3 | Guardias, reporte y PR | Todo en verde | guardias | HECHO |

## Riesgos
| Riesgo | Mitigación |
|---|---|
| La cifra de tablas selladas la cambian varias ramas | Quien entra segundo la corrige |
| Reversos perdidos antes de este arreglo | La consulta los encuentra; se corrigen con un ajuste aprobado |
