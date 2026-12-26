# Plan — Extracto, cierre de billetera y retenciones con el rol real de la base (E11)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: hallazgos N1, N2 y N3 de T1 (`evidencia/ajenos.txt` de su rama)
- Resultado observable: una persona saca su extracto, pide el cierre de su billetera y retiene o libera su saldo en un entorno
  donde el servicio corre con `svc_nucleo_financiero`. Hoy las tres cosas fallan.
- Kill-test: `integrationTest --tests '*CU13CU15CU16RolReal*'` en rojo.

## Alcance
- IN: CU-13 (retener y cerrar), CU-15 y CU-16 en `nucleo-financiero`; sus repositorios y pruebas.
- OUT: QR entre personas (N4, E1), límites (N5), retiro, tarifas, SQL y políticas, `BaseConRolReal`, asientos.
- Coordinación: los archivos eran de E1; se le pidieron. Sin su respuesta solo se escriben archivos nuevos.
- Ambigüedad: la orquestadora escribió «cierre de periodo»; el hallazgo de T1 es el cierre de la **billetera** (CU-16). Supuesto:
  es ese. El cierre contable diario es del personal y T1 no lo marcó como defecto.

## Hechos
| # | Hecho | Dónde |
|---|---|---|
| D1 | `saldo_diario_billetera`, `retencion_saldo`, `bloqueo_saldo`, `solicitud_cierre_billetera` y `certificado_saldo` solo las ve y escribe el personal o el sistema | políticas `pol_*_titular_*` |
| D2 | El criterio de la casa es validar que el recurso es de la persona y leer o escribir como sistema; no se abren políticas | ADR-093 de T1, `RetencionRepositorio.retener` |
| D3 | CU-16 no valida la titularidad en el código: hoy la da la política de fila sobre `cuenta_billetera` | `CU16CerrarBilletera.solicitar` |
| D4 | Si en CU-16 se abre solo la escritura, el bloqueo de autoridad y la retención siguen invisibles y el cierre pasa | hallazgo de T1 |
| D5 | El extracto resta la retención vigente: si no la ve, una cuenta con saldo retenido figura descuadrada | `ExtractoRepositorio.saldoCalculadoHasta` |

## H1 — La persona opera su billetera con el rol real
**CA:** Dada una persona con sesión PARTICIPANTE, cuando pide su extracto, su cierre o una retención, entonces funciona; y con una billetera ajena se rechaza sin efecto.
**DoD:** pruebas con el rol real, suite de `nucleo-financiero`, control de rol real de #989. **Estado:** HECHO

### H1.S1 — Reproducir y corregir
**CA:** cada fallo se ve en rojo antes del arreglo. **DoD:** `integrationTest --tests '*CU13CU15CU16RolReal*'`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Prueba con rol real de las cuatro operaciones | Falla hoy por los motivos de N1, N2 y N3 | `--tests '*CU13CU15CU16RolReal*'` en rojo, guardado en `evidencia/` | HECHO (`evidencia/rojo.txt`: 4 de 4 en rojo) |
| H1.S1.M2 | Acordar los archivos con E1 | Respuesta registrada | mensaje | HECHO (E1 cedió los archivos; en `CU13RetenerSaldo` solo pidió no cambiar firmas, y no hizo falta tocarlo) |
| H1.S1.M3 | CU-13: retener y cerrar | La propia anda; la ajena se rechaza | ídem en verde | HECHO (`evidencia/verde.txt`) |
| H1.S1.M4 | CU-15: extracto, también con saldo retenido | Cuadra; el ajeno se rechaza | ídem | HECHO (ídem) |
| H1.S1.M5 | CU-16: cierre, con titularidad validada en el código | Bloqueo y retención frenan; el ajeno se rechaza | ídem | HECHO (ídem) |

### H1.S2 — Entrega
**CA:** nada existente se rompe. **DoD:** regresión y gates. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Regresión de `nucleo-financiero` y controles | 0 fallos | `test webTest contractTest integrationTest testBarrido` y `verificar_rol_real.py` | HECHO (ídem) |
| H1.S2.M2 | REPORTE y aviso a E1, T1, R1 y la orquestadora | Escrito | archivo y mensajes | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Una prueba con contexto propio agota las conexiones de la suite | 66 fallos ajenos | Grupo de 3 conexiones y cierre del contexto al terminar |
| E1 cambia retenciones en su corrección de #976 | Conflicto | No se tocan sus archivos hasta que conteste |
| Leer como sistema sin validar antes | Se filtra lo ajeno | Titularidad explícita y prueba negativa por operación |
