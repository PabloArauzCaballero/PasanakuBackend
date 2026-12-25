> **AVANCE: 3 / 3 — 100,0 %.**

# Reporte — Repetir un retiro no falla, y el negocio ve la cuenta para retirar

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h16`, desde `dev`; unida a #1007, contrato 3.1.1
- Peldaño de evidencia: `TESTED`, por HTTP y con el rol real de la base

## Completado
| ID | Qué se logró | Prueba | Resultado |
|---|---|---|---|
| H1.S1.M1 | Repetir un retiro con la misma clave devuelve la misma orden en sus seis estados. Una sola orden y el mismo saldo | `CU11ReintentoSegunEstadoTest` | FAIL antes en `EN_PROCESO` y `REVERSADA`, PASS después |
| H1.S1.M2 | El administrador del negocio recibe la cuenta bancaria en su billetera, con su verificación y su espera. Ventas ve el saldo y no la cuenta | `CU148CuentaParaRetirarTest` | PASS |
| H1.S1.M3 | Regresión: `nucleo-financiero` 1.284 pruebas y `auditoria` 315, 0 fallas | los cinco corredores | PASS |

Salida: `evidencia/pruebas.txt`.

## A medias
ninguna.

## Pendiente
ninguna microtarea.

## Dinero (regla 91.6)
| Punto | Dónde se ve |
|---|---|
| Asientos | No cambian |
| Idempotencia | Seis estados, la misma clave: una orden, una retención |
| Cuadre | Con el defecto puesto a propósito se midió qué dejaba el 500: 900,00 disponible y 100,00 retenido, antes y después. **Respondía mal, no movía nada** |
| Reversa | No cambia. Una orden reversada se puede volver a consultar con su clave |
| Redondeo | No hay divisiones |

## Seguridad (regla 90.6)
- Amenaza: mostrarle la cuenta bancaria del negocio a quien no puede retirar. Control: solo con el rol `ADMIN` en ese socio, igual que en `consultarCuentaBancariaDeSocio`. Va enmascarada.

## No cubierto
- El portal abierto en un navegador: lo recorre T2.
- Kafka y los servicios reales juntos.

## Desvíos del plan
ninguno.

## Riesgos residuales
- Una app anterior que repita un retiro `EN_PROCESO` recibe un estado que su cliente no conoce y puede mostrar un error. Antes recibía el 500.
- **La confirmación del retiro de un negocio no se liga a monto ni destino** (P2 de T2). Hay que resolverlo antes de encender esos retiros, junto con el portal.
- El despachador sigue tomando órdenes en espera y avisa cada 30 s. Ahora el registro dice el código del motivo.
