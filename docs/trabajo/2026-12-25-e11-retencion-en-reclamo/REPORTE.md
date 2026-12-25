> **AVANCE: 7 / 8 — 87,5 %.**

# Reporte — Con un reclamo de entrega abierto, el dinero no vence solo (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h3`
- Peldaño: `TESTED`. PostgreSQL real y rol `svc_nucleo_financiero`, por HTTP. `publicidad` todavía no lo llama.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La base no cierra una retención en reclamo sin resolverlo, ni deja cambiar o quitar el reclamo (R-BIL-40) | `*Reclamo*` | PASS |
| H1.S1.M2 | Congelar: repetir da lo mismo; vencida, entregada, cerrada u otro reclamo se rechazan | ídem | PASS |
| H1.S1.M3 | A favor del negocio: el pago de siempre, asiento cuadrado (40,00 y 40,00), una vez | ídem | PASS |
| H1.S1.M4 | A favor del cliente: vuelve a su disponible, el libro no cambia, un solo aviso `RECLAMO_RESUELTO` | ídem | PASS |
| H1.S1.M5 | No vence ni se cancela con reclamo; la entrega con código paga y lo cierra | ídem | PASS |
| H1.S1.M6 | Carreras, diez rondas cada una: congelar y vencer, código y cliente, decisiones contrarias. Gana una sola | ídem | PASS |
| H1.S2.M1 | Generados, controles y regresión | `evidencia/regresion.txt` | PASS |

## A medias
### H1.S2.M2 — PR y avisos
- Qué anda: reporte y rama subida.
- Qué no anda: no hay PR.
- Qué falta exactamente: que entren #976 y #1006 (la rama ya los trae), integrar `dev`, repetir la regresión y abrir el PR.
- Dónde quedó: la rama; compila y pasa sus pruebas.

## Pendiente
Ninguna otra.

## Evidencia
- `evidencia/regresion.txt`.
- Artifact de capturas: ninguno, sin cambio visual.

### Dinero (regla 91.6)
1. **Asientos:** a favor del negocio, persona debe 40,00 y obligación con el aliado haber 40,00, con comisión cero. A favor del cliente no hay: la plata nunca salió.
2. **Idempotencia:** la misma decisión, repetida o a la vez, responde igual y ocurre una vez. La contraria responde `AP-CU13-03`.
3. **Cuadre:** desde el libro, el saldo de la persona queda en 960,00 o 1000,00 según la decisión.
4. **Reversa:** el pago al negocio se reversa con CU-14, como hoy.
5. **Redondeo:** el de `pagarAlAliado`, sin cambios.

### Seguridad (regla 90.6)
- **Amenaza:** que la persona, soporte u otro servicio muevan la plata en disputa. **Control:** solo `SERVICIO_PUBLICIDAD`, en la ruta y en el caso.
- **Prueba negativa:** `PagoAlAliadoWebTest` (401 y 403) y `CU13ReclamoDeCompraTest`.
- **Riesgo residual:** el núcleo confía en que `publicidad` manda la decisión de una persona; quién decidió queda en `conversaciones`.

## No cubierto
`publicidad` y `conversaciones` contra el núcleo real, una comisión distinta de cero por esta vía, y TEST.

## Desvíos del plan
Cancelar una compra en reclamo responde un código propio, `AP-CU13-15`. El contrato pedía rechazarla sin decir cuál.
Mis dos códigos eran 12 y 13, que #1006 ya usa para el segundo factor de la compra; git los unía sin choque. Quedaron en 14 y 15, y
`verificar_criterios.py` ahora falla si un código tiene dos nombres (24 que ya estaban así quedan listados y solo pueden bajar).

## Riesgos residuales
Un `nucleo-financiero` viejo con la base nueva: su vencimiento falla entero si hay una retención en reclamo. Se despliega antes de que `publicidad` congele.

## Decisiones y ambigüedades
| Tema | Supuesto | Confirma |
|---|---|---|
| Motivo del aviso | `RECLAMO_RESUELTO`, en lugar del motivo de la retención | E3 (así lo pidió) |
| Cuánto puede durar un reclamo | Sin tope en el núcleo: lo maneja soporte | Orquestadora |

## Para desplegar
Esquema, `nucleo-financiero` y recién después `publicidad`.
