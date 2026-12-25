> **AVANCE: 19 / 22 — 86,4 %.**

# Reporte — E11: libro de asientos en el backoffice

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225` (con #976 de E1 en `da4e1bb2`)
- Peldaño de evidencia: servidor `TESTED` con PostgreSQL y el rol real; backoffice `TESTED` contra backend simulado. El trabajo completo queda en `TESTED`.
- **Sin PR todavía.** R1 pide integrar antes la versión de #976 con su P0 y sus tres P1 corregidos.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 a M3 | Contrato 3.1.0 pactado, CU-192, CU-193 y ADR-091 | `compileJava`, `verificar_boveda.py`, `verificar_criterios.py` | PASS |
| H1.S2.M1 a M5 | Operación a asiento, control, filtros y exportación | `integrationTest` dirigido | PASS, 27 pruebas con M8 · `evidencia/regresion.txt`; nombres en `evidencia/servidor-integracion.txt` (guardada antes de M8) |
| H1.S2.M6 | Sin sesión 401, sin permiso 403, sin leer nada | `webTest`, `verificar_matriz_negativa.py` | PASS, 0 huecos |
| H1.S2.M7 | Tiempos con 400 000 movimientos | `EXPLAIN ANALYZE` | `evidencia/plan-de-consultas.txt` |
| H1.S2.M8 | Hallazgos de R1: asiento que no coincide y rastro sin persona conocida | `integrationTest --tests '*CU192*'` | PASS, 15 pruebas |
| H2.S1.M1 a M7 | Libro, detalle, operación, control, exportar, enlaces y menú | `test:front`, `test:a11y` | PASS, 1848 y 111 · `evidencia/backoffice.txt` |
| H2.S1.M8 | Capturas en 3 anchos y 2 temas, miradas las 42 | Playwright | PASS, 42 · `evidencia/visual.txt` |

## A medias
### H3.S1.M1 — Generados
- Qué anda: clientes, Postman, catálogos y simulado regenerados sobre `da4e1bb2`.
- Qué no anda: nada conocido.
- Qué falta exactamente: regenerar al integrar la corrección de #976.
- Dónde quedó: commiteado en la rama.

### H3.S1.M2 — Regresión
- Qué anda: `nucleo-financiero` completo (158, 188, 16 y 823 pruebas) y backoffice, sin fallos. El barrido marcó dos cifras en el código; corregido y verde.
- Qué no anda: nada conocido.
- Qué falta exactamente: repetir todo al integrar la corrección de #976. Las 823 de integración no se repitieron después del arreglo del barrido; sí las 27 del libro y las 188 web.
- Dónde quedó: rama subida.

### H3.S1.M3 — Entrega
- Qué anda: este reporte.
- Qué no anda: no hay PR.
- Qué falta exactamente: la corrección de #976, integrarla, repetir gates y abrir el PR a `dev`.
- Dónde quedó: pedido a E1 que avise.

## Pendiente
ninguna sin empezar.

## Evidencia
```text
nucleo-financiero completo: 158 + 188 + 16 + 823 pruebas, fallos 0
libro, tras el último cambio: testBarrido 4, webTest 188, integrationTest 27, fallos 0
backoffice: Tests 1848 passed (1848)
control, 30 días: 0,93 s · control, 9 meses: 2,85 s · primera página del libro: menos de 1 ms
```
- Regla 91.6: no aplica generar asientos ni reversar, porque es solo lectura. El cuadre sí: `CU193ExportarTest` compara los totales del archivo con la suma del mayor. No hay redondeo: los importes salen con sus dos decimales.
- Seguridad (90.6): la amenaza es leer o llevarse el libro sin permiso. Control: `AUDITORIA_LEER` o `CONTABILIDAD` para leer y `CONTABILIDAD_ERP_REPORTES` para exportar, con rastro en la misma transacción. Prueba negativa: `ControlContableWebTest`.
- Artifact de capturas: ninguno todavía; se publica con el PR.

## No cubierto
- Nada se probó en TEST ni con el backoffice contra el servidor real: las pantallas usan un backend simulado.
- El cruce de entregas se probó con cada mitad por separado, no con `entregas` y `nucleo-financiero` juntos.
- El control no ve coberturas, comisiones ni castigos de otros servicios cuyo evento no llegó.
- Lector de pantalla y teclado, a mano.

## Desvíos del plan
- El listado de «movimientos sin asiento» pasó a «por revisar», porque también trae los que no coinciden.
- Se detuvieron dos regresiones a mitad porque el código cambió; no se cuentan como evidencia.

## Riesgos residuales
- El control de nueve meses tarda casi 3 s con 400 000 movimientos. El rango tiene tope de 366 días.
- Una compra de hace segundos puede figurar como faltante hasta que llegue su asiento por evento; la pantalla lo avisa.
- Si una lectura mezcla operaciones con y sin persona conocida, el rastro nombra solo a las conocidas.

- En «Operación en el libro» el menú resalta «Períodos contables»; es un detalle de `menu.ts`, de E5.
- El tope de 5000 está en `application.yml`, en el contrato y en el texto del backoffice: cambiarlo es cambiar los tres.

## Decisiones y ambigüedades
- **A3 · DECISION_REQUIRED (Contabilidad):** con qué cuentas se asientan la transferencia entre personas, la inversión y su rescate. Hoy no generan asiento.
- **A1 (usuario):** exporta quien tiene `CONTABILIDAD_ERP_REPORTES`, sin permiso nuevo.
- **A2 (usuario):** tope de 5000 asientos por archivo.
- No verificado: el texto oficial de ISA 240 y el esquema SAF-T; se usaron fuentes secundarias.
