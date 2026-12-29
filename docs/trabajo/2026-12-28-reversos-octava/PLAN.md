# Plan — Octava tanda: reversos, restituciones y arreglos que no se habían unido

- Fecha: 2026-12-28 · Repos afectados: PasanakuBackend · Predecesor: séptima tanda (`e0a422605a`)
- Rama: `claude/f1-reversos-octava-20261228` · CU-14, CU-19, CU-21, CU-245
- Resultado observable: Contabilidad pide un reverso desde el libro, ve los reembolsos y reversos resueltos, y cierra una restitución entre dos personas.
- Kill-test: `POST /billetera/reversos` sigue en `tareas-que-no-cierran.txt`, o no existe `CU245CerrarRestitucion`.

## Descubrimiento
| # | Hecho | Dónde |
|---|---|---|
| D1 | Ninguna de las once piezas está en la séptima | `git merge-base --is-ancestor` |
| D2 | La base ya usa `R-BIL-58` para otra cosa, y 60 y 61: las reglas de CU-245 se renumeran | `docs/Restricciones.md` |
| D3 | Contratos en la séptima: `nucleo-financiero` 3.55.0, `aportes` 4.16.0 | los `openapi/*.yaml` |

## Alcance
- IN: traer y adaptar `43250719c1`, `f3589b65f1`, `2350b43463`, `454cb9f9d5`, `d0381c3f97`, `bed275d0bd`, `95f0776f5d`, `78b4093ba4`, `yaPagadoPor` de `7b01e63e3a`, `d904f5795c`, `5999c53de6`.
- OUT: el resto de `7b01e63e3a` (cotizar la comisión sin candado); encender `REEMBOLSO_DE_OTROS_CANALES_HABILITADO` o `REVERSO_DE_CUOTA_CON_QR_HABILITADO`; ramas ajenas, `dev`, `test`, `main` y TEST.
- Ambigüedades: si AportaYa puede absorber una pérdida y con qué cuentas (`DECISION_REQUIRED`, dueño y Contabilidad). Supuesto: apagado.

## H1 — Devoluciones a la vista y pedir un reverso
**CA:** Dado un contador, cuando abre una operación del libro, entonces puede pedir su reverso y después lo ve con su estado.
**DoD:** integración, web, specs y recorrido con capturas miradas. **Estado:** A MEDIAS

### H1.S1 — Traer 180 y el aviso
**CA:** pide quien puede pedir; autoriza otra persona. **DoD:** los de abajo. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Servidor: listados y pedir desde el libro | Pide 201; autorizar lo propio 403 | `integrationTest --tests '*CU14*' --tests '*CU19*' --tests '*CU192*'` y `webTest` → PASS | A MEDIAS |
| H1.S1.M2 | El aviso dice quién pidió y quién autorizó | El pacto lo exige | `integrationTest --tests '*CU14PactoConAportes*'` → PASS | HECHO |
| H1.S1.M3 | Pantalla y la línea borrada de `tareas-que-no-cierran.txt` | La tarea cierra | `vitest` de `tareas-por-rol` y `devoluciones` → PASS | A MEDIAS |

## H2 — Cerrar una restitución (CU-245)
**CA:** Dado un reverso autorizado sin plata, cuando dos personas registran cómo se resolvió, entonces queda constancia, asiento y nada pendiente.
**DoD:** integración con carrera, esquema dos veces, recorrido. **Estado:** A MEDIAS

### H2.S1 — Traer 200 y dejar apagado lo que absorbe
**CA:** sin decisión del dueño no se condona ni absorbe nada. **DoD:** los de abajo. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Modelo y reglas en la base | Dos vueltas sobre base con datos, sin error | `aplicar.sql` dos veces → sin diferencias | HECHO |
| H2.S1.M2 | Casos de uso y contrato | Dos personas; una carrera deja un asiento | `integrationTest --tests '*CU245*'` → PASS | A MEDIAS |
| H2.S1.M3 | Asumir la pérdida con llave propia, apagada | Apagada: se rechaza aunque estén las cuentas | `integrationTest --tests '*CU245*'` → PASS | A MEDIAS |
| H2.S1.M4 | Pantalla de Restituciones | Los cuatro estados | `vitest` y `restituciones.e2e.ts` → PASS | A MEDIAS |

## H3 — Arreglos sueltos
**CA:** cada uno se ve o se prueba. **DoD:** los de abajo. **Estado:** A MEDIAS

### H3.S1 — Tres arreglos
**CA:** los de abajo. **DoD:** los de abajo. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Repetir una cuota pagada sin `grupos` | Con `grupos` caído responde lo mismo | `integrationTest --tests '*CU21Repetir*'` → PASS | A MEDIAS |
| H3.S1.M2 | «Bs 500,00» en Cumplimiento | Formato común | `vitest` de cumplimiento → PASS | A MEDIAS |
| H3.S1.M3 | Botón e icono del extracto | Piezas de la base visual | `flutter test` de billetera → PASS, captura mirada | A MEDIAS |

## H4 — Cierre
**CA:** nada se rompe. **DoD:** los de abajo. **Estado:** A MEDIAS

### H4.S1 — Regresión
**CA:** cero fallas nuevas. **DoD:** salida en `evidencia/`. **Estado:** A MEDIAS
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Generados al día | Sin divergencia | `scripts/regenerar.sh` → 0 | A MEDIAS |
| H4.S1.M2 | Servicios tocados | 0 fallos | `spotlessCheck testBarrido contractTest` y `check` → PASS | A MEDIAS |
| H4.S1.M3 | Verificadores | Salida 0 | `verificar_*.py` y `test_*.py` → 0 | HECHO |
| H4.S1.M4 | Backoffice entero | 0 fallos | `yarn lint`, `test:front`, `test:a11y` → PASS | A MEDIAS |

## Microtareas agregadas el 2026-12-29
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | Unir el cierre de la séptima (`d678046aa`) | Sin choques ni cambios perdidos | `git merge` → automático, commit `97a4d77d7` | HECHO |
| H4.S2.M2 | El listado conserva quién aprobó tras confirmar el libro | Un reembolso `EJECUTADO` trae `resueltoPor` | `integrationTest --tests '*CU19ListadoTest'` → rojo antes, 2/2 después | HECHO |
| H4.S2.M3 | Las pruebas de `notificaciones` compilan | 0 errores | `:servicios:notificaciones:test testBarrido spotlessCheck` → PASS | HECHO |
| H4.S2.M4 | Explicaciones del backoffice bajo 200 líneas | El verificador pasa | `verificar_frontend.py` → 0 (sin `vitest`) | HECHO |

Las integraciones sin Docker corren con `APORTAYA_TEST_DB_URL` (`ComoElServicio`) sobre `pasanaku_1215`. Las que usan
`BaseDePrueba` (contextos Spring) siguen pidiendo Docker.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Choques con contratos y menú que crecieron desde el 25-dic | Se pierde algo de la séptima | Generados se regeneran; lo escrito a mano se une pieza por pieza |
