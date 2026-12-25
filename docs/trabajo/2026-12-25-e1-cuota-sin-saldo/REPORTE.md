> **AVANCE: 5 / 5 — 100,0 %.**

# Reporte — Pagar una cuota con un saldo que no alcanza

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h10b`, sobre la de #1034
- Peldaño de evidencia: `TESTED`, por HTTP y con el rol real de la base, con la regresión de los dos servicios en verde

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido: con Bs 99,99 se «pagaba» una cuota de Bs 100 | `:servicios:aportes:integrationTest --tests '*CU21SaldoInsuficiente*'` | FAIL antes del arreglo · `evidencia/pruebas.txt` |
| H1.S1.M2 | Con 99,99 o 0,00 se rechaza (AP-CU21-03) y no queda ningún pago; con 100,00 se paga. Si `nucleo-financiero` no contesta, no se cobra (AP-CU21-15). Repetir un pago hecho devuelve el mismo sin volver a preguntar | idem | PASS · `evidencia/pruebas.txt` |
| H1.S1.M3 | Pacto entre los dos servicios, probado de los dos lados | `*SaldoDeQuienPagaPorHttp*`, `*CuentaPropiaWeb*` | PASS · `evidencia/pruebas.txt` |
| H1.S1.M4 | Una cuenta suspendida puede leer su saldo, porque sigue pagando lo que debe | `*BilleteraSaldoWeb*`, `*CuentaPropiaWeb*` | PASS · `evidencia/pruebas.txt` |
| H1.S1.M5 | Regresión de los dos servicios: 1.717 pruebas sobre `dev`, y 1.741 en la unión anterior; 0 fallas. Sobre esta unión la corre el CI | `check webTest integrationTest` y cobertura | PASS · `evidencia/pruebas.txt` |

## A medias
ninguna.

## Pendiente
ninguna microtarea.

## Dinero (regla 91.6)
El cambio evita registrar un pago; no mueve plata. No cambia ningún asiento, reversa ni redondeo.

| Punto | Dónde se ve |
|---|---|
| Idempotencia | La misma clave, dos veces: el mismo `pagoId` y un solo pago |
| Nada creado al rechazar | `0 pagos, PENDIENTE` después de cada rechazo |

## Entre servicios (regla 98.8)
- Salto nuevo: `aportes` → `nucleo-financiero`, dos lecturas con el token de la persona, con tiempo máximo y circuito, antes de abrir la transacción.
- Dependido caído: probado con un servidor local que contesta 503 y con uno apagado. No se cobra.
- Qué queda inconsistente: si el saldo se gasta entre la pregunta y el débito, `nucleo-financiero` rechaza y el pago se compensa, como antes.

## Seguridad (regla 90.6)
Dos lecturas de `nucleo-financiero` quedan abiertas a una sesión restringida (CU-134): cuál es mi billetera y cuánto tengo. Siguen pidiendo su permiso, y cada persona ve solo lo suyo. Los movimientos siguen cerrados (probado: 403).

## No cubierto
- Los dos servicios reales juntos: `nucleo-financiero` y `grupos` son dobles en estas pruebas. A1 lo encontró con el stack real y puede repetirlo.

## Desvíos del plan
ninguno.

## Riesgos residuales
- **Una cuenta suspendida quizá tampoco pueda pagar hoy, por otra causa.** `aportes` consulta a `grupos` (`consultarAdmisibilidadDePago`) con el token de la persona, y esa ruta no está abierta a una sesión restringida. Lo leí en el código, no lo ejecuté. Es de `grupos`: lo tomó otra sesión.
- **Dos cuotas seguidas con plata para una sola** (hallazgo de R1). Con Bs 100, pagar dos cuotas de Bs 100 una detrás de la otra responde «pagada» las dos veces, porque `nucleo-financiero` todavía no debitó la primera. La segunda se deshace después: no se pierde plata, pero la persona vuelve a creer que pagó. Va en un PR propio, que es condición para TEST: «pagada» solo cuando el débito ocurrió, y aviso si se deshace.
- En una sesión restringida, `consultarSaldo` todavía acepta el permiso de ver billeteras de terceros. Hoy no se alcanza, porque un operador suspendido no entra. Se corrige en ese mismo PR.
- Pagar una cuota depende ahora de que `nucleo-financiero` conteste. Antes también hacía falta para mover la plata, pero más tarde.

## Decisiones y ambigüedades
ninguna abierta. Si no se puede saber el saldo, no se cobra.
