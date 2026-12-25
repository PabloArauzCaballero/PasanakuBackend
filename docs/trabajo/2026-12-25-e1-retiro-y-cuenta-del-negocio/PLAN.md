# Plan — Repetir un retiro no falla, y el negocio ve la cuenta para retirar

- Fecha: 2026-12-25 · Servicio: `nucleo-financiero` · Predecesor: ninguno, sale de `dev` · Origen: dos P1 de T2 (vuelta 6)
- Resultado observable: quien repite un retiro que ya avanzó recibe el mismo recibo; el administrador de un negocio ve en el portal su cuenta y puede retirar.
- Kill-test: repetir con la misma clave un retiro `EN_PROCESO` responde 500; el portal dice «todavía no hay una cuenta bancaria» con la cuenta verificada.

## Hallazgos (en el código de `dev`)
- `SalidaRetiro.estado` admite cuatro estados; la base, seis más `BORRADOR`, que nadie escribe. El despachador pasa la orden a `EN_PROCESO` solo, cada 30 s.
- El contrato promete `BilleteraDeSocio.cuentaBancaria`, y nada la completa. El portal decide con ese campo.
- Se compararon los demás estados del contrato con los `CHECK` de la base: `MiRetiro`, `RetiroDeSocio`, bloqueos, conciliaciones, reversos y asientos coinciden.

## Alcance
- IN: los dos defectos, y el código del error en el registro del despachador.
- OUT: que la confirmación del retiro de un negocio se ligue a monto y destino (P2 de T2: va antes de encender esos retiros, con el portal); las pantallas.
- Ambigüedades: ninguna. La cuenta la ve solo quien tiene el rol `ADMIN`, igual que en `consultarCuentaBancariaDeSocio`.

## H1 — El retiro dice la verdad
**CA:** Dado un retiro en cualquier estado, cuando se repite con la misma clave, entonces devuelve la misma orden. **DoD:** pruebas por HTTP y regresión. **Estado:** HECHO

### H1.S1 — Los dos defectos
**CA:** los dos se reproducen antes y no después. **DoD:** las de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Repetir un retiro en cada estado | 201 con la misma orden y su estado; una sola orden, nada más retenido | `*CU11ReintentoSegunEstado*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M2 | La cuenta del negocio en su billetera | `ADMIN` la ve, con su verificación y su espera; `VENTAS` no; sin cuenta, nula | `*CU148CuentaParaRetirar*` | HECHO (`evidencia/pruebas.txt`) |
| H1.S1.M3 | Regresión de `nucleo-financiero` | 0 fallas | los cinco corredores | HECHO (`evidencia/pruebas.txt`) |
