> **AVANCE: 7 / 10 — 70,0 %.** (microtareas de este plan). En los planes de origen se cerraron 9 filas: alta-atlas H3.S3.M3, H8.S4.M4, H10.S1.M6, H10.S1.M7, H10.S3.M1; campaña H3.S6.M1, H3.S14.M1; y 2 DESCARTADO por D25 (H3.S1.M1, H3.S1.M2).

- Fecha: 2026-12-09 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec3-atlas-campania-20261209`
- Peldaño de evidencia, por área: app Flutter (goldens/widget) **TESTED** en Linux con 3 anchos × 2 temas y capturas mirados (los 18 PNG nuevos) → `VERIFIED_FUNCTIONAL_ONLY` no aplica: hubo inspección visual; sin regresión completa del módulo. Campaña CU-10/CU-12 **VERIFIED** en runtime contra stack local (sin gateway Kong, con router por prefijo; sin Docker de imágenes reconstruidas).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Flutter 3.44.8 en Linux | `flutter --version` | PASS |
| H1.S1.M2 | Stack local: 8 servicios + tarifas UP | `levantar.sh` | PASS · `evidencia/h1-levantar.txt` |
| H2.S1.M1 | Goldens de la app 364/364 en Linux | `flutter test test/goldens` | PASS · `evidencia/h2-app-goldens-linux.txt` |
| H2.S1.M2 | `diseno_flutter` 466/466 + 58 generadores | `flutter test …` | PASS · `evidencia/h2-diseno-*.txt` |
| H2.S2.M1 | Selector de soporte con teclado (widget) y 18 goldens del detalle de grupo (compare 18/18) | `flutter test` | PASS · `evidencia/h3s3m3-widget-linux.txt`, `h8-s4-m4-detalle-compare.txt` |
| H3.S1.M1 | CU-90 organizador: DESCARTADO por D25 | — | decisión |
| H3.S2.M1 | CU-12 (misma clave → misma transacción, libro D=C) y CU-10 (3 acreditaciones → 1 abono, asiento 26 D=H 200,00), negativos CU-22/CU-11/objeto ajeno | scripts `ensayo/` | PASS · `evidencia/h3-s5-m1-recarga.txt`, `h3-s6-m1-transferencia.txt`, `h3-s14-m1-cu22-cu11.txt` |

## A medias
### H3.S3.M1 — resto de la campaña (H7.S1.M3, H7.S2.M1, H5.S4.M5, H5.S5.M1, H5.S6.M1, H6.S8.M1)
- Qué anda: `campania_todo.py` contra el stack: 0 respuestas 5xx; B18 y B19 ya cerrados en código; specs cu02 pasan.
- Qué no anda: H7.S1.M3: el alta actual responde 400 `AP-VAL-02` con el script viejo; exige el servicio `kyc` y almacén de objetos (ENVIRONMENT). El resto exige capturas con datos reales o reconstruir imágenes.
- Qué falta: levantar `kyc` + almacén, alta con el contrato vigente, login de la cuenta aprobada; capturas del backoffice.
- Dónde quedó: solo evidencia y plan; sin cambios de producto.
### H2.S2.M2 — filas de teléfono/AVD (alta-atlas H2.S1.M1, H6.S3.M8, H10.S2.M1–M5; H6.S2.M3 es de Pablo)
- Qué anda: nada nuevo. Qué no anda: no hay AVD, teléfono ni cuenta de ensayo en el contenedor. Qué falta: correrlas en emulador/dispositivo con backend. Dónde quedó: sin cambios.
### H4.S1.M1 — portar-atlas H1.S1.M4 y recorrido-real-local H2.S2.M2
- Sin cambios: necesitan simulador y pila completa con navegador sobre cuentas.

## Pendiente
Ninguna fila nueva.

## Evidencia
Ver `evidencia/` (salidas literales de los comandos). Cuentas y clave de ensayo: sintéticas, locales, fuera del repo.

## No cubierto
Regresión completa de Flutter/backoffice; Android real; captura en app/backoffice de CU-10/CU-12; repetición idempotente de CU-11 (requiere TOTP enrolado); `entrada-estricta.spec.ts` del backoffice (10 fallos ENVIRONMENT: falta `packages/simulado/generado/erp.json`).

## Desvíos del plan
Se agregó el router `ensayo/router.py` (sustituye a Kong) y se levantó `tarifas`, necesario para CU-10/CU-11 («No se pudo confirmar el costo»).

## Riesgos residuales
- La transferencia P2P (CU-12) no genera asiento contable (`asiento_contable_id` NULL); regla 91.1.5 pide decidir con el contador si debe.
- Esqueleto de carga en tema claro con contraste casi nulo (visto en los 6 PNG claros de «cargando»); no corregido.

## Decisiones y ambigüedades
D25 (cierra H3.S1.M1/M2), D1, D2, D5, D28. Ambigüedad: asiento de CU-12 → a Pablo/contador.

> **dec6 (2026-12-10):** ver `../2026-12-10-dec6-atlas/REPORTE.md`: contratos de alta y kyc cerrados contra doble; esqueleto de carga en claro corregido; H10.S2.M4 y H6.S3.M8 siguen abiertas (dispositivo).
