> **AVANCE: 7 / 7 — 100 %.** Cerrado con pruebas corridas el 2026-12-30 ([evidencia](evidencia/cierre-2026-12-30.txt)); lo que abajo dice SIN CORRER ya corrió.

# Reporte — De un negocio frenado por Cumplimiento no sale plata

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h26` (sobre la condición 108, `…-h25`)
- Peldaño: `TESTED` con PostgreSQL y rol reales. **`publicidad` es un doble: su parte (E7) todavía no está en `dev`.**

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `cuenta_billetera` suma `freno_version` y `frenada_en`, opcionales | esquema aplicado dos veces sobre una base de `dev` y otra de `test`; verificadores | rc=0 |
| H1.S1.M2 | Se entera por aviso. Repetido, tardío y salteado no confunden: vale la versión más alta | `*CU149NegocioFrenado*`, `*FrenoDeSocioPacto*` | PASS |
| H1.S1.M3 | Pedir un retiro: frenado, 409 AP-CU149-06; si `publicidad` no contesta, 503 AP-CU149-07. Nada retenido ni movido | `*CU149NegocioFrenado*`, `*FrenoPorHttp*` | PASS |
| H1.S1.M4 | Un retiro ya pedido espera sin mandarse y sale al liberarse | `*CU149NegocioFrenado*` | PASS |
| H1.S1.M5 | El freno y el despacho a la vez, diez vueltas: después del freno ninguna orden se pone en camino | `*CU149NegocioFrenado*` | PASS |
| H1.S1.M6 | La billetera muestra disponible 0,00 y lo retenido en `enRevision`; lo cobrado después entra retenido. Ni mensaje ni log dicen el motivo | `*CU149NegocioFrenado*` | PASS |
| H1.S1.M7 | Regresión de `nucleo-financiero` y `auditoria`, y barrido del repo | cinco corredores, `testBarrido` | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: la parte de E7 en `dev`, y que el portal muestre `enRevision`.

## Dinero (regla 91.6)
| Punto | Respuesta |
|---|---|
| Asientos | Ninguno: frenar y liberar no tocan el libro. Con 1.000,00 de ventas y 250,00 más durante el freno, el libro dice 1.250,00 y lo retenido también |
| Idempotencia | Un aviso repetido se descarta. Repetir la clave de un retiro ya pedido devuelve su orden, aunque esté frenado |
| Cuadre | Lo que se muestra retenido es el disponible del libro |
| Reversa | Liberar: el saldo vuelve a estar disponible |
| Redondeo | No hay divisiones |

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Amenaza | Que saque la plata mientras llega el freno, o que se entere de por qué lo frenan |
| Control | `FrenoDelNegocio`: pregunta antes de cada salida y decide con la billetera bloqueada, la misma fila que escribe el aviso |
| Prueba | Carrera de diez vueltas, respuesta vieja después del aviso, `publicidad` sin contestar; el mensaje no nombra cumplimiento, listas ni freno |
| Riesgo residual | Lo que ya se mandó al banco antes del freno no se puede traer de vuelta |

## Microservicios (regla 98.8)
- **Saltos:** retiro del negocio → `publicidad` (rol) → `publicidad` (freno). Son dos consultas sueltas, no una cadena.
- **Caída:** sin respuesta, no sale plata. Un aviso perdido no abre nada, porque se pregunta en cada salida.
- **Queda inconsistente:** hasta que llega el aviso, la consulta de la billetera puede mostrar disponible un saldo que no se va a poder retirar.

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Contra `publicidad` y Kafka reales. El aviso se probó desde el ejemplo del pacto, sin broker.

## Desvíos del plan
ninguno

## Riesgos residuales y deuda
- **Orden de despliegue:** `publicidad` con la parte de E7 va primero. Sin su ruta, ningún negocio puede retirar.
- El despacho automático de retiros solo toma los de personas; los de un negocio hay que despacharlos uno por uno. Es de antes.

## Decisiones y ambigüedades
- El freno se guarda en la billetera y no en una tabla aparte, porque esa es la fila que bloquean los retiros. La historia de frenos y sus motivos es de `publicidad`.
- **Provisorio, de la orquestadora (falta Cumplimiento):** devolverle al comprador una venta de un negocio frenado se permite, solo por un reclamo resuelto y a la misma cuenta que pagó. Si el comprador es dueño, representante o miembro del negocio, espera a Cumplimiento: ese caso todavía no está en el código.
