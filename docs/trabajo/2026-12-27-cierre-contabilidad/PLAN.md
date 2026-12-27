# Plan — Cierre de contabilidad, extracto y libro de asientos

- Fecha: 2026-12-27 · Repos afectados: PasanakuBackend · Predecesor: E15 y E11 (2026-12-25)
- Rama: `claude/f1-cierre-contabilidad-20261227`, desde `claude/f1-tanda-cuatro-20261227` (`deeb430c9`)
- Resultado observable: cada fila de contabilidad de `PENDIENTES.txt` queda HECHO con su prueba corrida, o BLOQUEADO con quién la destraba.
- Kill-test: una fila marcada HECHO cuya prueba no figura en `evidencia/`, o da rojo en la punta final.

## Alcance
- IN: las filas 25-e15-*, 25-e11-asiento-de-transferencias, 25-e11-reversar-un-reverso, 25-e11-rescate-de-inversion y 25-restitucion-pendiente. Alarmas nuevas: ALR-73 a ALR-76.
- OUT: cálculo del IVA (lo define Contabilidad), PR de Pablo, dependabot, #972, fusiones a dev/test/main, encender el pago automático o el banco.
- Ambigüedades registradas: ninguna nueva todavía.

## H1 — La lista, contra el código
**CA:** Dada cada fila de la lista, cuando se revisa, entonces dice si ya entró, si falta o quién la destraba.
**DoD:** salidas en `evidencia/`. **Estado:** EN CURSO

### H1.S1 — Verificar y completar
**CA:** ninguna fila sin veredicto. **DoD:** las filas de abajo. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Traer lo que no entró: control diario del libro (`-h17`), con ALR-73 y ALR-74 | Un faltante provocado aparece y suena | `integrationTest --tests '*CU230*'`, `webTest`, prueba de alarmas | TODO |
| H1.S1.M2 | Traer «aprobado no es devuelto» (`-h19`), con ALR-75 | Aprobado sin devolver no figura ejecutado | `integrationTest --tests '*CU19*'`, pantalla | TODO |
| H1.S1.M3 | Traer el preaviso que corre desde que consta (`-h16`) | Sin constancia, el precio no rige | `:servicios:tarifas:integrationTest` | TODO |
| H1.S1.M4 | Notas de crédito de publicidad sin asentar (H3.S1.M9) | Frenan el cierre de su mes y no otro | `integrationTest --tests '*NotaDeCredito*'` | TODO |
| H1.S1.M5 | Reportes contables descargables (H5) | Debe = haber y saldo = mayor | `integrationTest`, `test:front` | TODO |
| H1.S1.M6 | P3 de las revisiones del extracto (H4.S1.M9) | Cada uno con su prueba, o dicho que no está escrito | pruebas de app, web y servidor | TODO |
| H1.S1.M7 | Regresión de los módulos tocados, verificadores y front | 0 fallas | `integrationTest`, `check`, `yarn test:front`, `verificar_*.py` | TODO |
| H1.S1.M8 | Estados en los PLAN.md de origen, REPORTE y aviso | Cada fila con su veredicto y prueba | lectura | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Ramas viejas con choques en esquema y contratos | Regresión silenciosa | Unir de a una, regenerar y correr las suites |
| Android, iOS y teléfono real | No se pueden probar acá | BLOQUEADO con quién lo destraba |
