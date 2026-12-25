> **AVANCE: 17 / 17 — 100,0 %.**

# Reporte — Grupos en problemas (64-A)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e7-kyp-proveedores-20261225`
- Peldaño: servidor `TESTED` contra PostgreSQL · pantalla `VERIFIED_FUNCTIONAL_ONLY` con capturas miradas, contra backend simulado.
  El del trabajo es el más bajo: **`TESTED`**.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1 | Un reemplazo exige el incumplimiento firme y tres personas distintas; queda quién hizo cada paso; quien organiza ya no aprueba | `:servicios:garantia:{test,webTest,integrationTest}` | PASS |
| H2 | Ejecutar un reemplazo y disolver están apagados, por HTTP y por acuerdo del grupo, sin tocar nada | igual | PASS |
| H3.S1.M1–M2 | Lista de grupos trabados y vista previa que cuadra al centavo y no guarda | igual | PASS |
| H3.S1.M3 | Pantalla de solo lectura en Operación | specs y `e2e/grupos-en-problemas.e2e.ts` | PASS, 6 de 6 |
| H3.S1.M4 | Un grupo creado de verdad, alguien que no paga y dos que sí: se ve el problema, la vista previa da 200,00 y cuadra, y nada se reemplaza ni se disuelve | `recorrido/recorrido_grupos.py` con los 17 servicios | PASS, 41 de 41 · `evidencia/01-servicios-reales.txt` |
| H4.S1 | Contrato de eventos para 64-B, con lo que pidieron E11 y E1 | PLAN, H4 | revisado; sin programar |
| H5.S1.M1–M3 | Ni quien sale ni quien entra interviene; cupo, grupo y persona son los del expediente; uno en curso, y el que no va se descarta | `CU66DelExpedienteTest`, servidor y base | PASS |
| H5.S1.M4 | Los reemplazos viejos a medio camino terminan en `FALLIDO` y lo escrito no cambia | base con el esquema de `dev` y seis filas viejas, actualizada dos veces | PASS |
| H5.S1.M5–M6 | La pantalla no cuenta algo que no pasó y muestra la diferencia con el libro; todo contra los 17 servicios | specs, `e2e/grupos-en-problemas.e2e.ts`, recorrido | PASS |

## A medias
ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| — | — | ninguna. 64-B se planifica aparte, cuando se decida la prorrata |

## Evidencia
```text
$ aplicar.sql y sembrar.sql, dos veces sobre base vacía            -> salida 0 las cuatro
$ :servicios:garantia:test :webTest :integrationTest               -> BUILD SUCCESSFUL in 2m 31s
$ playwright e2e/grupos-en-problemas.e2e.ts                        -> 6 passed (3 anchos x 2 temas)
$ backoffice: 1983 de 1984; la que fallaba (un estado vacio sin explicar) se corrigio y esa prueba y las de la pantalla se repitieron en verde
$ gates python -> todos con salida 0
```
- Artifact de capturas: los publica el CI del PR (`backoffice-capturas-<sha>`), en `grupos-en-problemas/`.

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Sacar a alguien que todavía puede defenderse | `exigirFirme` en los tres pasos | `CU66DebidoProcesoTest.sinFirmeza` |
| Quien sale o quien entra decide su propio reemplazo | `ReglasDelReemplazo` en los tres pasos y R-GAR-40; si `grupos` no dice quién es, 503 | `nadieDecideLoSuyo`, `gruposNoContesta` |
| Reemplazar en el cupo de otro, o meter a alguien de otro grupo | `exigirQueSeaDelExpediente`, `exigirElegible` y R-GAR-41 | `elCupoYQuienEntra` |
| Una sola persona lo hace todo | servicio, `UPDATE` con precondición y R-GAR-40 en la base | `personasDistintas`, `laBaseTambien` |
| Mirar los atrasos o la plata de otros | permisos de backoffice y rastro por persona; sin rastro no se lee | `GruposTrabadosWebTest.nadieMas`, `vistaPreviaSinDuenos` |

## Dinero (regla 91.6)
No genera asientos: nada mueve plata. La vista previa usa el mismo reparto de la disolución; la prueba de cuadre reparte 400,00 con
importes desparejos y suma igual. No hay división, así que no hay redondeo ni residuo.

## No cubierto
- TEST.
- El rechazo por interruptor apagado (`AP-CU66-09`, `AP-CU67-07`) no se alcanza por HTTP: hoy nadie tiene `GRUPO_ADMINISTRAR` y todos reciben 403 antes. Está probado en `CU66DebidoProcesoTest` y `CU67ApagadaYVistaPreviaTest`.
- En el recorrido se escribieron a mano la propuesta de reemplazo y el paso del tiempo.
- Con un acuerdo de disolución votado, que el mensaje quede en la cola muerta: se probó el rechazo, no con Kafka.
- Proponer por HTTP con un candidato: nadie tiene `GRUPO_ADMINISTRAR`. Está probado contra PostgreSQL y con el cliente real frente a un servidor local.
- La actualización sobre `dev` se probó agregando antes a mano `transaccion_billetera.orden_inversion_id`, que falta declarar (lo corrige E11).

## Desvíos del plan
- El recorrido real encontró un defecto: si nadie había aportado, la vista previa respondía 422 y la pantalla mostraba un error. Ahora sale vacía y lo explica.
- La regla R-GAR-19 pasó a R-GAR-40: el número lo usó E6 y entró primero.
- El alcance original era una pantalla con acciones. La orquestadora lo partió en 64-A y 64-B tras el diagnóstico.
- Se agregó una entrada en `nucleo/menu.ts`, que es de E5.

## Riesgos residuales
- **Los reemplazos de antes que estaban a medio camino pasan a `FALLIDO`** al actualizar: no guardaban quién los propuso ni quién entraba. Hay que proponerlos de nuevo.
- La vista previa dice «Integrante 1, 2…»: `grupos` no informa qué participante ocupa cada cupo.
- Los días de atraso se cuentan desde que se detectó: `dias_mora_actuales` no se actualiza en ningún lado.
- **Quien entra no acepta en ningún lado, y al ejecutar no se vuelve a comprobar que siga en el grupo** (R6). No tiene efecto mientras
  ejecutar esté apagado; las dos cosas son condición para encenderlo (PLAN, H4).

## Decisiones y ambigüedades
| Pregunta | Supuesto | Confirma |
|---|---|---|
| ¿El grupo vota el reemplazo? | No se comprueba todavía; ejecutar está apagado | Usuario |
| ¿Quién puede entrar? | Alguien de ese grupo, activo o aceptado a falta de firmar | Usuario |
| ¿Quién descarta uno mal propuesto? | `RIESGOS_GESTIONAR`, con motivo | Usuario |
| ¿Quién propone y quién aprueba? | Propone quien organiza; aprueba `RIESGOS_GESTIONAR` | Usuario |
| ¿Quien entra puede asumir parte de la deuda? | No: la debe quien sale. Y para entrar tiene que aceptar en la app con código (provisorio, orquestadora) | Usuario |
| Si no alcanza, ¿se espera o se prorratea? | Hoy se rechaza | Usuario |
