# Reporte — CU-58: la bitácora muestra a cada uno lo que su permiso alcanza

> **AVANCE: 7 / 7 — 100 %.**

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e16-bitacora-reservada-20261226` · Base: c801b368c
- Peldaño de evidencia alcanzado: `TESTED` en los servicios y el esquema; pantalla revisada con capturas contra un doble.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Las pruebas nuevas fallan sin el cambio | `CU58BitacoraReservadaTest` | 4 en rojo de 4 |
| H1.S1.M2 | La base marca lo que escribe el servicio de cumplimiento (R-AUD-18) | misma prueba | PASS |
| H1.S1.M3 | Sin el permiso no llega por lista, filtro, página, cuenta ni id; tampoco el número de secuencia ni los hash de la cadena | misma prueba y `BitacoraControllerWebTest` | PASS |
| H1.S1.M4 | Lo escrito antes de la marca también se cubre | misma prueba | PASS |
| H1.S1.M5 | El historial de reportes sigue el permiso de cada reporte | misma prueba | PASS |
| H1.S1.M6 | La pantalla avisa siempre que hay registros que piden otro permiso | `yarn test:front` y capturas | PASS, 2156/0 |
| H1.S1.M7 | Esquema, derivados y regresión | suites y scripts del CI | PASS |

## A medias
ninguna

## Añadido al unir la séptima (2026-12-29)
- Las pruebas que habían quedado sin correr pasan: `CU58BitacoraReservadaTest` 5/0, `BitacoraControllerWebTest` 7/0, `ReportesHistorialWebTest` 7/0.
- `BITACORA_RESERVADA_LEER` ya está sembrado en esta rama (tres cargos de Cumplimiento, con segundo factor; decidido por el dueño el 2026-12-30; Cumplimiento lo confirma antes de usar plata real).
- El contrato de auditoría pasa a 1.3.0 (la séptima ya usaba 1.2.0).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Confirmar los cargos con `BITACORA_RESERVADA_LEER` antes de usar plata real | decidido por el dueño (2026-12-30) | Cumplimiento |

## Evidencia
```text
auditoria:         355 pruebas, 0 fallas
nucleo-financiero: 1524 pruebas, 0 fallas · BUILD SUCCESSFUL in 13m 17s
portal:            293 archivos, 2156 pruebas · typecheck y lint 0
simulado:          744 pruebas
esquema:           OK · una base de c801b368c se actualiza dos veces por los dos caminos, sin perder filas, y queda igual que una nueva.
humo:              R-AUD-18 tg_bitacora_evento_reservada presente · sin FALLA
```
- Amenaza considerada: que alguien con `AUDITORIA_LEER` llegue a una fila que no le toca, o deduzca que existe.
- Control: `BitacoraRepositorio.listar` y `buscarPorId` filtran en la misma consulta; `ConsultarBitacora.aEventoBitacora` omite lo que dejaría contar; `HistorialDeReportesRepositorio.ejecuciones`.
- Capturas: 30, en tres anchos y dos temas, miradas en la sesión. No se publicaron.

## No cubierto
- El estado de error de la pantalla no quedó capturado. No se modificó.
- Sin el permiso, la tabla ya tampoco muestra la columna del hash. Se comprobó con la prueba de pantalla; las capturas son de antes de ese cambio.
- El recorrido del contrato (`contractTest`): en esta base no hay ninguno para auditoría. Hay que correrlo al unir con la línea que lo trae.
- Un servicio desplegado, y la pantalla contra el servidor real: se probó con respuestas simuladas.

## Desvíos del plan
- La marca se pensó dentro de la función del trigger. La prueba mostró que no se ponía: las funciones de regla corren como su dueño. La condición pasó al trigger.
- Se sumó omitir la secuencia y los hash de la cadena (el del registro, por la revisión): con ellos se podía contar lo que falta.

## Riesgos residuales
- Las filas de antes se reconocen por entidad y motivo. Si un servicio distinto de cumplimiento anota algo reservado, tiene que poner la marca él.
- Quien no tiene el permiso no puede comprobar a mano la cadena de hashes; la comprobación de la base no cambia.
- Orden de despliegue: el esquema va antes que `nucleo-financiero` y `auditoria`.

## Decisiones y ambigüedades
- `secuencia` y `hashRegistro` dejan de ser obligatorios en el contrato (auditoría 1.2.0). La única pantalla que la usa está adaptada.
- Auditoría interna no recibe el permiso hasta que lo decida Cumplimiento.
