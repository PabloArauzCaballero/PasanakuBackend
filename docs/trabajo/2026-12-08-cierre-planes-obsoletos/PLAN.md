# Plan — Cerrar lo que no sirve y no dejar entrar lo que rompe

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (docs) · Predecesor: `2026-12-08-auditoria-cierres-nube`
- Resultado observable: los planes superados quedan cerrados con motivo, y ningún PR con un riesgo de regresión entra a `dev`.
- Kill-test: un PR rechazado aparece mergeado, o un plan cerrado no tiene su motivo.

## Alcance
- IN: decisión de Pablo del 2026-12-08: «los planes que no sirvan ponelos como cerrados y lo que esté mal revertirlo».
- OUT: descartar trabajo vivo del producto solo para subir el número.
- Ambigüedades registradas: qué plan «no sirve». Criterio tomado: plan que no pasó de planificación Y cuyo resultado observable lo entregó otro plan. Confirmar con Pablo.

## H1 — Cierre y rechazo
**CA:** Dado un plan superado o un PR que rompe un contrato, cuando se revisa, entonces el plan queda DESCARTADO con motivo y el PR queda cerrado sin mergear.
**DoD:** `plan_status.py` + `gh pr view`.
**Estado:** HECHO

### H1.S1 — Decisiones
**CA:** cada decisión con su motivo escrito.
**DoD:** comandos de cada fila.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | recarga-simulada-hexagonal: veredicto fila por fila (HECHO con prueba si CORR-A lo entregó; DESCARTADO solo si ese diseño no se hizo y otro lo cubre) | cada fila con evidencia o motivo propio | `plan_status.py` + `evidencia/recarga-filas.txt` | HECHO — recarga-simulada: 7 HECHO, 18 DESCARTADO (14 de diseño hexagonal no adoptado + 4 superadas), 2 A MEDIAS y 28 pendientes reales (`../2026-10-24-recarga-simulada-hexagonal/evidencia/cierre-1208-*.txt`) |
| H1.S1.M2 | Rechazar #770: achica `ck_pago_canal` a 2 canales mientras `EntradaCobro` acepta 7 (regla 96.4) | #770 CLOSED sin merge | `gh pr view 770 --json state` = CLOSED | HECHO |
| H1.S1.M3 | Revisar en `dev` lo que ya entró: #757, #760, #768, #771, #772, #774 | nada que revertir, o revertido | regresión completa del PR `dev`→`test` (#780) | HECHO — nada para revertir: #757/#760 verificados en la auditoría; #768 con CI y E2E contra TEST; #771/#773 aditivos con comportamiento por defecto igual |
| H1.S1.M4 | Semilla: billetera BOB para las cuentas sintéticas A y B, con los mismos valores que `AperturaDeBilleteras` | 2 filas; la segunda corrida inserta 0 | `generar_semillas.py` + psql ×2 | HECHO — 2 billeteras; base descartable 2→2 y TEST con `sembrar_test.sh` «cambios: 0» en la 2.a corrida (`evidencia/H1.S1.M4-semilla-billeteras.txt`) |
| H1.S1.M5 | Recarga en vivo en TEST con la cuenta A: pedir, pagar de prueba, repetir con la misma clave y con otra | acredita una vez; el saldo sube exactamente 25,00 | `node vivo/m6.mjs` + consulta al mayor | HECHO — 0,00 → 25,00 una sola vez; misma transacción con la misma clave y con otra (`../2026-10-24-recarga-simulada-hexagonal/evidencia/cierre-1208-recarga-en-vivo-test.txt`). Hallazgo: sin asiento en el mayor |

