# Plan — Con la cuenta suspendida se puede ver y pagar la propia cuota

- Fecha: 2026-12-25 · Servicios: `aportes`, `grupos`, `identidad`, plataforma `comun-web` · Predecesor: #1060 (`…-h8`) · Origen: hallazgo de E2
- Resultado observable: una persona suspendida ve sus grupos y sus cuotas y paga la suya; no puede sacar, transferir ni comprar.
- Kill-test: con la sesión restringida, `GET /grupos/participaciones` da 403.
- **Preparado, sin fusionar:** lo decide el usuario.

## Hallazgos
- CU-134 (D-6) ya lo prevé: quien está suspendido entra con sesión restringida para «ver su medida, defenderse, pagar y reclamar». Solo quedaron abiertas algunas rutas (`@PermitidoEnRestriccion`).
- Pagar la cuota está abierto en `aportes`, pero no anda: `aportes` le pregunta a `grupos` si la cuota es suya **con el token de quien paga**, y `grupos` lo rechaza. Tampoco se puede pedir el desafío del segundo factor.
- La app no distingue la suspensión de otra falta de permiso: las dos dan AP-SEG-01.

## Alcance
- IN: abrir mis participaciones, el detalle de mi grupo, la pregunta de `aportes`, mis cuotas, mi estado en el grupo y el desafío solo para PAGO_CUOTA; un código propio, AP-SEG-02.
- OUT: movimientos de la billetera, pago automático, retirar, transferir, comprar, recargar; la pantalla (E17); las rutas del reclamo.
- Ambigüedades: (1) si se aplica, a confirmar con el usuario. (2) Sin saldo no puede pagar, y recargar no está en lo pedido: a confirmar con el usuario junto con lo anterior.

## Estados de la cuenta
| Estado | Sesión | Cuota | Lo demás |
|---|---|---|---|
| ACTIVO | completa | ve y paga | igual que hoy |
| SUSPENDIDO | restringida | ve y paga | 403 AP-SEG-02 |
| BLOQUEADO_SEGURIDAD | no entra | no | no |
| Billetera congelada por autoridad o Cumplimiento | completa | ve; el débito lo rechaza la billetera | igual que hoy; nunca AP-SEG-02 |

## H1 — Paga lo que debe
**CA:** Dada una cuenta suspendida, cuando la persona entra, entonces ve su cuota y la paga, y nada más. **DoD:** pruebas web por ruta y regresión. **Estado:** HECHO

### H1.S1 — Las rutas y el código
**CA:** se abre solo la lista. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Código AP-SEG-02 | Restringida fuera de la lista da AP-SEG-02; falta de permiso sigue en AP-SEG-01 | `*GuardiaDeRestriccion*` | HECHO |
| H1.S1.M2 | `grupos` y `aportes` | Se abren las rutas de la lista y ninguna otra | `*CuentaSuspendida*` | HECHO |
| H1.S1.M3 | `identidad` | El desafío se abre solo para PAGO_CUOTA | `*CuentaSuspendida*` | HECHO |
| H1.S1.M4 | Lo que mueve plata sigue cerrado | Retirar, transferir, comprar, pagar QR y recargar dan 403 AP-SEG-02 | `*CuentaSuspendida*` | HECHO |
| H1.S1.M5 | Regresión de los cuatro | 0 fallas | los cinco corredores | HECHO |
| H1.S1.M7 | Interruptor propio para ver cuotas y grupos, apagado y solo las tres lecturas que hacen falta (pedido de la orquestadora) | Apagado, las tres dan AP-SEG-02 | `*CuentaSuspendida*` | HECHO |
| H1.S1.M6 | Interruptores separados: pagar con saldo y pagar por QR (pedido de la orquestadora) | Cada uno abre solo lo suyo; si falta, queda cerrado | `*GuardiaDeRestriccion*` | HECHO |
