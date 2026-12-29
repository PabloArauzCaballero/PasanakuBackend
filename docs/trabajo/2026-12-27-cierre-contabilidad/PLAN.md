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
**DoD:** salidas en `evidencia/`. **Estado:** A MEDIAS: tres microtareas bloqueadas

### H1.S1 — Verificar y completar
**CA:** ninguna fila sin veredicto. **DoD:** las filas de abajo. **Estado:** A MEDIAS: tres microtareas bloqueadas

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Traer lo que no entró: control diario del libro (`-h17`), con ALR-73 y ALR-74 | Un faltante provocado aparece y suena | `integrationTest --tests '*CU230*'`, `webTest`, prueba de alarmas | HECHO: `CU230*Test`, `probar_con_el_rol.py` |
| H1.S1.M2 | Reembolso con saldo: ejecutado solo cuando el libro confirma, con ALR-75 | Aprobado sin devolver no figura ejecutado | `:servicios:aportes:integrationTest`, app | HECHO (`753c1eb4f`): sin `-h19` |
| H1.S1.M3 | Traer el preaviso que corre desde que consta (`-h16`) | Sin constancia, el precio no rige | `:servicios:tarifas:integrationTest` | HECHO: suites de `tarifas`; detrás de `TARIFAS_PREAVISO_DESDE_CONSTANCIA=false` |
| H1.S1.M4 | Notas de crédito de publicidad sin asentar (H3.S1.M9) | Frenan el cierre de su mes y no otro | `:servicios:erp:integrationTest --tests '*CierreConNotas*'` | HECHO (`5fd8f321a`): R-CTB-61, con E14 unido desde la sexta |
| H1.S1.M5 | Reportes contables descargables (H5) | Debe = haber y saldo = mayor | `integrationTest`, `test:front` | HECHO: `CU193ReportesTest`, specs y capturas |
| H1.S1.M6 | Observaciones de la revisión del extracto (H4.S1.M9) | Cada una con su prueba, o anotada con su motivo | pruebas de app, web y servidor | HECHO: ver `REPORTE.md`, Revisión del extracto |
| H1.S1.M7 | Regresión de los módulos tocados, verificadores y front | 0 fallas | `integrationTest`, `check`, `yarn test:front`, `verificar_*.py` | HECHO: ver `REPORTE.md`, Evidencia |
| H1.S1.M9 | Un reporte de un mes cerrado no cambia: usa el período contable y muestra aparte la fecha del hecho | El mismo mes da lo mismo antes y después de un asiento tardío | `integrationTest --tests '*CU193MesCerradoTest'` | HECHO: `8c149e3ae` |
| H1.S1.M8 | Estados en los PLAN.md de origen, REPORTE y aviso | Cada fila con su veredicto y prueba | lectura | HECHO: estados en los PLAN de origen y `REPORTE.md` |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Ramas viejas con choques en esquema y contratos | Regresión silenciosa | Unir de a una, regenerar y correr las suites |
| Android, iOS y teléfono real | No se pueden probar acá | BLOQUEADO con quién lo destraba |

## H4 — Octava tanda (pedido de la coordinadora, 2026-12-28)
**CA:** Dado el código ya escrito que no entró, cuando se trae a esta rama, entonces compila, sus pruebas pasan y los interruptores siguen apagados.
**DoD:** suites dirigidas de los módulos tocados, `contractTest` y `scripts/verificar_*.py` en verde. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | IVA calculado por el servidor | Un IVA distinto del calculado se rechaza | `tarifas:test/webTest/integrationTest`, `contractTest` | HECHO (`93fc5c987`) |
| H4.S1.M2 | Reembolsos aprobados sin devolver: lista, pantalla y alarma | Un reembolso aprobado sin confirmar se ve en la lista y sale al confirmarse | `aportes:integrationTest`, `contractTest` | HECHO |
| H4.S1.M3 | La cuota por QR reembolsada o reversada vuelve al saldo (apagado) | Con el interruptor encendido en prueba, se acredita una sola vez | `nucleo-financiero:integrationTest` dirigido | HECHO |
| H4.S1.M4 | Unir la séptima aprobada (`ed537ea0e`) | La rama la contiene y los módulos tocados pasan | suites dirigidas | HECHO (`6838ef0d9`) |
| H4.S1.M5 | Reintentar un reembolso ya pagado repite la confirmación sin mover dinero | Un pedido nuevo repite el aviso; la reentrega no | `CUConsumoDeReembolsosTest`, `CUReembolsoDeRecargoTest` | HECHO |
| H4.S1.M6 | Extracto: corte el primer día, concepto en otro alfabeto, lista cortada con servidor anterior | Los tres tienen prueba | `flutter test`, `comun-documentos:test` | HECHO |
