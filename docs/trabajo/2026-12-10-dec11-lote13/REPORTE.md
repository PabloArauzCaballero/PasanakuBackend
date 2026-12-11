# Reporte — dec11 lote13 (app Flutter web contra el stack completo)

> **AVANCE: 4 / 7 — 57,1 %** (filas asignadas con fila abierta: H7.S2.M3, H7.S2.M4, H3.S1.M2, H3.S1.M3, atlas H1.S1.M4, cierres H1.S1.M7, cierres-2 H1.S1.M3; HECHO: H7.S2.M3, H3.S1.M2, H1.S1.M7 y H1.S1.M3, esta última ya lo estaba al empezar). Las 3 abiertas dependen de TEST (red) o de un teléfono físico.

- Fecha: 2026-12-11 · Rama: `claude/dec11-lote13-20261210` · Plan: [PLAN.md](./PLAN.md)
- Peldaño de evidencia: VERIFIED para el recorrido de recarga en la app web (consola y red revisadas; capturas inspeccionadas); `REGRESSION_VERIFIED` no se declara: no se corrió la regresión del módulo ni los gates (ver No cubierto).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H7.S2.M3 (recarga-simulada-hexagonal) | App real en Chromium contra el stack local: ingreso → recargar Bs 50 → QR → pago de prueba → acreditada → saldo 250 → 300 | `node evidencia/recorrido.cjs` (+ `conciliacion-recarga.sql`, `idempotencia-pago.sh`) | PASS: `evidencia/recorrido-web.salida.txt`, `capturas/`, `conciliacion-recarga.salida.txt`, `idempotencia-pago.salida.txt` |
| H3.S1.M2 (dec4-recarga-tanda2) | Espejo de H7.S2.M3 | — | PASS por la fila de origen |
| H1.S1.M7 (dec3-cierres) | Espejo de H2.S1.M3 (produccion-beta) y H3.S1.M1 (D32), ambos ya HECHO | — | PASS por las filas de origen |
| H1.S1.M3 (dec3-cierres-2) | Ya estaba HECHO; no hay fila EN CURSO | — | sin cambio |

Reversa y redondeo (91.6): la recarga no tiene reversa ni división en esta ruta; el mayor cierra: 6 asientos CONFIRMADOS debe = haber = 50,00 y 0 asientos descuadrados en todo el mayor.

## A medias
### H7.S2.M4 — recorrido en TEST
- Qué anda: el recorrido por API en TEST (evidencia previa) y ahora el mismo recorrido desde la app contra el stack local.
- Qué no anda: TEST no responde desde esta sesión (curl 000; el proxy rechaza el host con 403).
- Qué falta exactamente: correr `apps/movil/scripts/recarga_en_test_vivo.sh` o el recorrido web apuntando a TEST con red habilitada.
- Dónde quedó: sin cambios; la fila queda como estaba.

### H3.S1.M3 (dec4) — capturas en iPhone/TestFlight
- Qué anda: capturas desde la app web (ver arriba). Qué no anda: iPhone. Falta: Pablo en persona con TestFlight. Dónde quedó: sin cambios.

### H1.S1.M4 (atlas) — rendimiento en Android gama media
- Qué anda: analizador y doble. Qué no anda: la medición de cuadros. Falta: correrla en el dispositivo (comando en la fila). Dónde quedó: fila pasada de BLOQUEADO a A MEDIAS con las cuatro respuestas.

## Pendiente
Ninguno.

## Evidencia
Carpeta `evidencia/`: `servidor_web.mjs` (sirve la web y reenvía `/api`), `base.cjs`, `recorrido.cjs`, `recorrido-web.salida.txt` (red y consola), `capturas/` (8 PNG: antes, monto, cotización, QR, acreditada, después, tablet, escritorio), `conciliacion-recarga.sql/.salida.txt`, `idempotencia-pago.sh/.salida.txt`. Stack: `bash despliegue/ensayos/ciclo_central_stack.sh` (18/18 sanos). Cuentas sintéticas sembradas con `sembrar_test.sh`; claves y semilla TOTP solo en memoria/`/tmp`, nada en el repo.

## No cubierto
- `patrol test` en teléfono, `yarn humo:recorrido` (CLI Postman ausente, Yarn 4 no descargable), cámara, biometría, rendimiento.
- Capturas solo en tema claro y en estados con datos (no se ejercitó vacío/error de la recarga).
- La regresión del módulo, `testBarrido`, gates de catálogo/Postman/gateway y el PR a dev: pendientes en esta sesión.
- Consola: un 422 en `GET /usuarios/{id}/verificacion` (cuenta sintética sin expediente KYC), esperado y no nuevo.

## Desvíos del plan
- El build web release exige TLS y un host no loopback (`validarGateway`): se usó `api.aportaya.test` con certificado autofirmado local y `--no-web-resources-cdn` (gstatic bloqueado).

## Riesgos residuales
- «Volver a mi billetera» no responde ≈5 s tras acreditar (celebración); no se tocó, queda anotado.

## Decisiones y ambigüedades
- Se interpretó que el recorrido web reemplaza a `patrol` para el CA «saldo correcto» según la consigna del lote; supuesto a confirmar con Pablo.
