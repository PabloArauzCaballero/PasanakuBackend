> **AVANCE: 8 / 8 — 100 %.**

# Reporte — Antes de conectar un banco real: guardar, después pedir, y nunca dos veces

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h38`, sobre #1125, unida con la corrida 4
- Peldaño de evidencia alcanzado: `REGRESSION_VERIFIED` en el servidor, con PostgreSQL real y dobles de banco. Sin banco real ni TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Un solo puerto para mandar plata por un banco: compara clave, importe y moneda, y un estado incoherente no se construye | `*BancoPagador*` | PASS |
| H1.S1.M2 | El doble en memoria y el del proceso simulado cumplen el contrato del adaptador | `*Contrato*`, `*BancoDeEnsayo*` | PASS |
| H1.S1.M3 | Retiros de personas y de negocios cumplen el contrato de quien paga, con la base real | `*ContratoConElBanco*` | PASS |
| H1.S1.M4 | No queda el camino que llamaba al banco antes de guardar | `grep -rn instruirPago servicios` | PASS |
| H1.S1.M6 | Un negocio repite un retiro con la misma clave: sale el mismo, cambie la cuenta, el rol o la bandera | `*CU149RetiroRepetido*` | PASS |
| H1.S1.M7 | Un retiro de negocio igual a otro reciente, con otra clave: 422 AP-CU11-25, seguidos o a la vez; si dice que es otro, sale | `*CU149RetiroIgual*` | PASS |
| H1.S1.M8 | Unión con la corrida 4 | verificadores y regresión | PASS |
| H1.S1.M5 | Regresión de `nucleo-financiero`, `auditoria`, `plataforma` y barrido | cinco corredores, `testBarrido` | PASS |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: que entregas (E4) implemente el mismo contrato, y el portal (E3) muestre el aviso de retiro igual.

## Dinero (regla 91.6)
1. **Asientos:** los de siempre: el pago usa el camino que ya estaba probado.
2. **Idempotencia:** la clave que ve el banco es la orden. Respuesta perdida y aviso repetido: una operación y una salida del libro.
3. **Cuadre:** dos retiros iguales a la vez de 100,00 dejan una orden y 100,00 retenidos.
4. **Reversa:** un rechazo que llega después del pago no lo deshace solo: se anota la discrepancia.
5. **Redondeo:** no hay divisiones.

## Seguridad (regla 90.6)
- Amenaza: que un retiro de negocio salga dos veces porque el portal perdió la clave.
- Control: `RetiroIgual`, con la billetera bloqueada, y la clave buscada antes que nada.
- Prueba: `CU149RetiroIgualTest` y `CU149RetiroRepetidoTest`.
- Riesgo residual: `esOtro` lo manda el portal; tiene que preguntarlo, no ponerlo solo.

## Evidencia
- `evidencia/pruebas.txt`.
- Artifact de capturas: ninguno: sin cambio visual.

## No cubierto
- Un banco real: no hay ninguno contratado. Los dos adaptadores son dobles declarados.
- Con los servicios reales y en TEST.
- `test:front` y `lint` sobre esta rama: se corren sobre la punta de más arriba, que incluye este contrato.

## Desvíos del plan
- Se sumó el aviso de retiro igual para negocios, a pedido de R7 y E3, y la unión con la corrida 4, que lo necesitaba.

## Riesgos residuales
- El contrato exige que el banco recuerde la clave mientras la orden siga abierta: hay que pedírselo por escrito.

## Decisiones y ambigüedades
- Qué banco: sin decidir. Lo decide el usuario.
