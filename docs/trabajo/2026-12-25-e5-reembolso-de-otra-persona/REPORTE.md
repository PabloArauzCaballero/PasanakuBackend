> **AVANCE: 7 / 7 — 100,0 %.**

# Reporte — El reembolso de una cuota lo aprueba otra persona que la que la pagó

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h22`, sobre #1174 (`c8a576eb2`)
- Peldaño de evidencia alcanzado: `TESTED`, con PostgreSQL y el rol del servicio. No se probó en TEST.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M3 | Ni quien pagó ni el titular de la cuota aprueban su reembolso, ni rechazan el que pidió otra persona; si no se sabe de quién es, no se decide | `:servicios:aportes:integrationTest` | PASS, `evidencia/01-suites.txt` |
| H1.S1.M4 | La lista «Por autorizar» lo dice y no ofrece los botones | `ng test` | PASS |
| H1.S2.M1–M2 | Una cuota que no se pagó con la billetera no se pide ni se aprueba (AP-CU19-20), con interruptor apagado | `CU19CanalSinReembolsoTest` | PASS |
| H1.S1.M5 | Revisión de las demás autorizaciones de dinero | lectura y pruebas | informada a la coordinación |

## A medias
ninguna.

## Pendiente
ninguna.

## Evidencia
- `evidencia/01-suites.txt`.
- Artifact de capturas: ninguno: la tarjeta ya mostraba ese aviso para reversos y comisiones.

## Entre servicios (regla 98.8)
- `aportes` le pregunta a `grupos` de quién es la cuota, con su identidad de servicio y antes de abrir la transacción. Pacto
  `aportes-grupos-titular-de-la-cuota`, probado de los dos lados. Con `grupos` caído no se aprueba nada: queda pedido.

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Que decida quien recibe la plata | AP-CU19-09 en el servicio, R-BIL-57 en la base | `CU19QuienPagoNoApruebaTest` |
| Que se escriba sin pasar por el servicio | disparador en el historial del reembolso | `laBase` |

## No cubierto
- TEST y los servicios reales a la vez.

## Desvíos del plan
- La aprobación pasó a su propia clase, `CU19AprobarReembolso`, para que la comprobación no dependa de la ruta.

## Riesgos residuales
- En un pago automático la base no sabe quién pagó: ahí solo lo impide el servicio.
- Desplegar `grupos` antes que `aportes`: si no, `grupos` no reconoce la pregunta y ningún reembolso se aprueba.

## Decisiones y ambigüedades
ninguna.
