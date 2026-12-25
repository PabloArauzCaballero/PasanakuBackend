# Plan — Contabilidad automática completa y extracto bancario (E15)

- Fecha: 2026-12-25 · Repos afectados: este · Predecesor: #976 y #1006 (E1), #1007 y `claude/e11-libro-asientos-20261225` (E11)
- Rama: `claude/e15-contabilidad-extracto-20261225` · Decisión: ADR-097
- Resultado observable: todo movimiento de plata deja su asiento solo; si falta uno, Contabilidad se entera ese día; y la persona descarga de la app o la web un extracto como el de un banco, que cierra al centavo con su saldo.
- Kill-test: mover plata de una persona a otra y mirar si hay asiento; pedir el extracto y sumar sus líneas.

## Alcance
- IN: matriz de cobertura; reglas contables por hecho en datos; asientos que faltan; control diario con alarma y caso; extracto (servidor, app, web, backoffice); diario, mayor y sumas y saldos descargables.
- OUT: tasas, impuestos y reconocimiento de ingresos sin definición de Contabilidad; el libro en pantalla (E11); el ERP y sus pantallas (E14); fusionar; servidores y TEST.
- Ambigüedades registradas: en `MATRIZ.md`, cada una con recomendación y a quién confirmarla.

## H1 — Saber qué hecho tiene asiento y cuál no
**CA:** Dado cualquier hecho económico del sistema, cuando se consulta la matriz, entonces dice si hoy asienta, con qué cuentas y si cuadra, comprobado al ejecutarlo.
**DoD:** prueba de la matriz ejecutada contra PostgreSQL y el plan de cuentas real; `MATRIZ.md` enviada a la orquestadora.
**Estado:** EN CURSO

### H1.S1 — Descubrimiento y matriz
**CA:** cada fila tiene resultado ejecutado o dice «leído, sin ejecutar». **DoD:** salida en `evidencia/`. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Base integrada de E1 y E11 | Compila con las cuatro ramas unidas | `./gradlew :servicios:nucleo-financiero:testClasses` → exit 0 | HECHO |
| H1.S1.M2 | Ejecutar cada hecho contra el plan real | Cada evento o caso de uso da REGISTRADO, rechazo o nada | `integrationTest --tests '*CU24MatrizContableTest'` → salida pegada | HECHO |
| H1.S1.M3 | `MATRIZ.md` con huecos y dudas | Enviada a la orquestadora | mensaje entregado | EN CURSO |

## H2 — Ningún hecho de plata sin asiento
**CA:** Dado un hecho de la matriz sin asiento, cuando ocurre, entonces nace su asiento en la misma transacción o por evento, una sola vez.
**DoD:** los cinco puntos de la regla 91.6 por hecho; regresión del módulo.
**Estado:** TODO

### H2.S1 — Motor de reglas en datos
**CA:** las cuentas de cada hecho se leen de datos versionados, no del código. **DoD:** pruebas del motor y verificación de deriva. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | ADR-097 | Registra motor, auxiliar, fecha valor y control | `python3 scripts/verificar_boveda.py` → 0 errores | TODO |
| H2.S1.M2 | Fecha valor en el asiento y auxiliar en la línea | La base los guarda y rechaza una línea de pasivo con personas sin auxiliar | `integrationTest --tests '*AuxiliarContable*'` | TODO |
| H2.S1.M3 | Reglas por hecho en datos | Cambiar la regla cambia el asiento sin tocar código | `integrationTest --tests '*ReglaContable*'` | TODO |

### H2.S2 — Asientos que faltan
**CA:** cada hueco de la matriz queda cerrado, o frenado como provisorio con su duda. **DoD:** la prueba de la matriz sin huecos sin explicar. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Transferencia entre personas y a grupo | Un asiento entre auxiliares; dos envíos, uno | `integrationTest --tests '*AsientoDeTransferencia*'` | TODO |
| H2.S2.M2 | Comisión devengada entra al mayor | El evento real de `tarifas` queda REGISTRADO con el plan real | `integrationTest --tests '*CU24MatrizContableTest'` | TODO |
| H2.S2.M3 | Los demás huecos, uno por fila al cerrar la matriz | — | se parte al cerrar H1 | TODO |

## H3 — Si falta un asiento, alguien se entera
**CA:** Dado un hecho sin asiento o un descuadre, cuando corre el control diario, entonces hay métrica, alarma y caso para Contabilidad.
**DoD:** control ejecutado con un faltante provocado; regla de alarma evaluada. **Estado:** TODO

### H3.S1 — Control diario
**CA:** compara hechos, asientos, saldos y custodia. **DoD:** pruebas en camino feliz, peor caso y límite. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Comparar las cuatro cifras por día | Un faltante provocado aparece; un día sano, nada | `integrationTest --tests '*ControlDiario*'` | TODO |
| H3.S1.M2 | Métrica y alarma, pactadas con E6 | La alarma salta con el faltante | `promtool test rules` | TODO |
| H3.S1.M3 | Caso para Contabilidad | Un caso por hallazgo, sin duplicar | `integrationTest --tests '*CasoContable*'` | TODO |

## H4 — Extracto como el de un banco
**CA:** Dada una persona con movimientos, cuando descarga su extracto, entonces ve saldo inicial, cada movimiento con saldo corrido, totales y saldo final, que cierra al centavo con su saldo.
**DoD:** pruebas de servidor, app y web; capturas miradas. **Estado:** TODO

### H4.S1 — Servidor
**CA:** sale del mayor y no se emite si no cierra. **DoD:** pruebas abajo. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Movimientos con saldo corrido, en día de La Paz | Mes vacío, 23:59 y 00:00, y 5000 movimientos cierran | `integrationTest --tests '*Extracto*'` | TODO |
| H4.S1.M2 | PDF y CSV | Los totales del archivo son los del mayor | `test --tests '*Extracto*'` | TODO |
| H4.S1.M3 | Código para verificar que es auténtico | Uno alterado o inventado se rechaza | `integrationTest --tests '*VerificarExtracto*'` | TODO |
| H4.S1.M4 | Solo la persona; el backoffice, enmascarado y con motivo | Ajena, 403; con motivo, rastro | `webTest` y `BaseConRolReal` | TODO |

### H4.S2 — App y web
**CA:** descargar y compartir desde la app y la web. **DoD:** pruebas y capturas en tres anchos y dos temas. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | App: elegir mes o rango, descargar y compartir | Cuatro estados resueltos | `flutter test` | TODO |
| H4.S2.M2 | Página web para verificar un extracto | Auténtico, alterado e inexistente se distinguen | pruebas de la web | TODO |

## H5 — Reportes contables descargables
**CA:** Dado un período, cuando Contabilidad descarga diario, mayor o sumas y saldos, entonces los totales son los del mayor.
**DoD:** pruebas de servidor y backoffice, capturas miradas. **Estado:** TODO

### H5.S1 — Diario, mayor y sumas y saldos
**CA:** extiende el libro de E11 sin duplicarlo. **DoD:** abajo. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Servidor | Debe = haber y saldo final = saldo de la cuenta | `integrationTest --tests '*ReporteContable*'` | TODO |
| H5.S1.M2 | Backoffice | Descarga con rastro y permiso | `yarn test:front` | TODO |

## H6 — Cierre
**CA:** todo lo hecho tiene evidencia y revisión de R1. **DoD:** regresión y `REPORTE.md`. **Estado:** TODO

### H6.S1 — Regresión y entrega
**CA:** módulo en verde. **DoD:** abajo. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Generados y verificadores | Sin deriva | `verificar_boveda.py`, `verificar_criterios.py` | TODO |
| H6.S1.M2 | Regresión del módulo | 0 fallos | suites de los servicios tocados | TODO |
| H6.S1.M3 | Reporte y aviso a R1 | `REPORTE.md` completo | mensaje entregado | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| #976, #1006 y #1007 cambian antes de entrar | Rehacer la integración | La rama local los une; se vuelve a integrar al fusionarse |
| Cuentas que solo Contabilidad define | No se puede cerrar para producción | Provisorias, frenadas por `CUENTAS_LOGICAS_APTO_PRODUCCION` |
| E14 usa el mismo motor | Dos formas de asentar | Contrato del motor avisado a E14 antes de construir |
