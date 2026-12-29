# Plan — medición UIF de operaciones en bolivianos

- Fecha: 2026-12-28 · Rama: `claude/f1-cierre-erp-20261227` · Predecesor: rama `claude/e18-cotizacion-diaria-20261225`
- Resultado observable: una operación en bolivianos se mide con la cotización que guarda la carga diaria.
- Kill-test: con solo la fila de la carga diaria, una operación en bolivianos queda sin evaluar.

## Alcance
- IN: traer y adaptar los commits `7f2fa14100`, `51064bd16b`, `fa39aa18b6`, `6d312fdf88`, `c83281fa9c`, `19cf8138e3`, `b92081eee3`.
- OUT: reescribirlos; los demás bloques de rescate tienen su propio plan.

## H1 — Las operaciones en bolivianos se miden
**CA:** Dado solo la cotización de la carga diaria, cuando llega una operación en bolivianos, entonces se evalúa y guarda con qué cotización.
**DoD:** suites de `cumplimiento`, `tarifas` y backoffice tocadas y `verificar_*.py` en verde. **Estado:** HECHO

### H1.S1 — Traer los commits
**CA:** el de H1. **DoD:** el de H1. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Traer `7f2fa14100` | la fila de la carga diaria mide | pruebas de cumplimiento | HECHO |
| H1.S1.M2 | Traer `51064bd16b` | cotización manual por dos personas | pruebas de tarifas | HECHO |
| H1.S1.M3 | Traer `fa39aa18b6` y `6d312fdf88` | corregir vuelve a medir | pruebas de cumplimiento y tarifas | HECHO |
| H1.S1.M4 | Traer `c83281fa9c`, `19cf8138e3`, `b92081eee3` | pantalla y barridos | pruebas de backoffice y tarifas | HECHO |
| H1.S1.M5 | Regresión y verificadores | sin fallas | suites completas | HECHO |

### H1.S2 — Hallazgos de la revisión del SHA 3c7715dfb
**CA:** ningún hallazgo de la revisora queda sin atender o sin declarar. **DoD:** pruebas dirigidas y regresión de `cumplimiento`, `tarifas` y backoffice. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | La consulta previa usa la regla del motor | en bolivianos anuncia lo que el motor crea | `*PrimeraCorridaRepositorioTest` | HECHO |
| H1.S2.M2 | Lo medido antes de la regla se puede cotejar | el cotejo no falla y nada pasa a medido sin cotización | `*CU41RechazosDeCotizacionTest` | HECHO |
| H1.S2.M3 | Carga manual de un día viejo con operaciones esperando | dos personas; mide y vuelve a medir las ventanas | `*CotizacionDeDiaViejoRepositorioTest`, `*CotizacionTardiaRepositorioTest` | HECHO |
| H1.S2.M4 | Comprobar qué lista #1217 | declarado el despliegue conjunto | lectura de la carpeta de #1217 | HECHO |
| H1.S2.M5 | Un solo valor de vigencia, marcas de provisorio y correcciones viejas | las tres se cumplen | pruebas de `cumplimiento` y backoffice | HECHO |

## H2 — Los cinco bloques de ERP que quedan
**CA:** Dado el pedido de la octava, cuando se identifica cada bloque, entonces se trae con su prueba.
**DoD:** la suite dirigida de cada bloque. **Estado:** BLOQUEADO

DECISION_REQUIRED: esta rama no tiene ningún plan que diga cuáles son los cinco bloques. La lista de cambios sin unir está en la página
privada de traspaso, que esta sesión no puede abrir. Quien coordina o el dueño tiene que pasar la lista. No se adivinó el alcance.

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Bloque ERP 1 (sin identificar) | se define con la lista | pruebas del bloque | BLOQUEADO |
| H2.S1.M2 | Bloque ERP 2 (sin identificar) | se define con la lista | pruebas del bloque | BLOQUEADO |
| H2.S1.M3 | Bloque ERP 3 (sin identificar) | se define con la lista | pruebas del bloque | BLOQUEADO |
| H2.S1.M4 | Bloque ERP 4 (sin identificar) | se define con la lista | pruebas del bloque | BLOQUEADO |
| H2.S1.M5 | Bloque ERP 5 (sin identificar) | se define con la lista | pruebas del bloque | BLOQUEADO |

Contrato simulado (regla 65): el cambio no depende de un tercero; la cotización llega como fila sintética, correcta, límite e inválida.
