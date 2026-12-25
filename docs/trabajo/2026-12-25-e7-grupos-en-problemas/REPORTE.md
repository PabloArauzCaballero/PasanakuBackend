> **AVANCE: 11 / 12 — 91,7 %.**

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
| H3.S1.M4 | Un grupo creado de verdad, alguien que no paga y dos que sí: se ve el problema, la vista previa da 200,00 y cuadra, y nada se reemplaza ni se disuelve | `recorrido/recorrido_grupos.py` con los 17 servicios | PASS, 34 de 34 · `evidencia/01-servicios-reales.txt` |
| H4.S1.M1 | Contrato de eventos para 64-B | PLAN | escrito |

## A medias
ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M2 | TODO | Que E11 y E1 revisen el contrato |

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
| Una sola persona lo hace todo | servicio, `UPDATE` con precondición y R-GAR-22 en la base | `personasDistintas`, `laBaseTambien` |
| Mirar los atrasos o la plata de otros | permisos de backoffice y rastro por persona; sin rastro no se lee | `GruposTrabadosWebTest.nadieMas`, `vistaPreviaSinDuenos` |

## Dinero (regla 91.6)
No genera asientos: nada mueve plata. La vista previa usa el mismo reparto de la disolución; la prueba de cuadre reparte 400,00 con
importes desparejos y suma igual. No hay división, así que no hay redondeo ni residuo.

## No cubierto
- TEST.
- El rechazo por interruptor apagado (`AP-CU66-09`, `AP-CU67-07`) no se alcanza por HTTP: hoy nadie tiene `GRUPO_ADMINISTRAR` y todos reciben 403 antes. Está probado en `CU66DebidoProcesoTest` y `CU67ApagadaYVistaPreviaTest`.
- En el recorrido se escribieron a mano la propuesta de reemplazo y el paso del tiempo.
- Con un acuerdo de disolución votado, que el mensaje quede en la cola muerta: se probó el rechazo, no con Kafka.
- La aplicación del esquema sobre una base de `dev` con reemplazos ya aprobados.

## Desvíos del plan
- El recorrido real encontró un defecto: si nadie había aportado, la vista previa respondía 422 y la pantalla mostraba un error. Ahora sale vacía y lo explica.
- La regla R-GAR-19 pasó a R-GAR-22: el número lo usó E6 y entró primero.
- El alcance original era una pantalla con acciones. La orquestadora lo partió en 64-A y 64-B tras el diagnóstico.
- Se agregó una entrada en `nucleo/menu.ts`, que es de E5.

## Riesgos residuales
- **Los reemplazos de antes no se pueden aprobar**: no guardaban quién los propuso. Hay que proponerlos de nuevo.
- La vista previa dice «Integrante 1, 2…»: `grupos` no informa qué participante ocupa cada cupo.
- Proponer dos veces crea dos propuestas; ya pasaba. Va en 64-B.
- Los días de atraso se cuentan desde que se detectó: `dias_mora_actuales` no se actualiza en ningún lado.

## Decisiones y ambigüedades
| Pregunta | Supuesto | Confirma |
|---|---|---|
| ¿El grupo vota el reemplazo? | No se comprueba todavía; ejecutar está apagado | Usuario |
| ¿Quién propone y quién aprueba? | Propone quien organiza; aprueba `RIESGOS_GESTIONAR` | Usuario |
| Si no alcanza, ¿se espera o se prorratea? | Hoy se rechaza | Usuario |
