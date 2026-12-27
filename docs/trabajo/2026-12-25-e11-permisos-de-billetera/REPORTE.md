> **AVANCE: 7 / 7 — 100,0 %.**

# Reporte — Extracto, cierre de billetera y retenciones con el rol real de la base (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225`, sobre #976 en `da4e1bb2`
- Peldaño de evidencia: `REGRESSION_VERIFIED` en local para `nucleo-financiero`. No se probó en TEST ni desde la app.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los tres fallos de T1 reproducidos por HTTP | `integrationTest --tests '*CU13CU15CU16RolReal*'` | 4 de 4 en rojo · `evidencia/rojo.txt` |
| H1.S1.M2 | Archivos cedidos por E1 | mensaje | Sí |
| H1.S1.M3 | La persona libera su retención | ídem | PASS · `evidencia/verde.txt` |
| H1.S1.M4 | La persona saca su extracto, también con saldo retenido | ídem | PASS |
| H1.S1.M5 | La persona pide el cierre de su billetera; un bloqueo o una retención lo frenan | ídem | PASS |
| H1.S2.M1 | Regresión y controles | suite completa y `verificar_rol_real.py` | 829 de integración, 0 fallos |
| H1.S2.M2 | Reporte y avisos | — | Hecho |

### Qué pasaba y cómo se corrigió
| Operación | Qué le pasaba a la persona | Arreglo |
|---|---|---|
| Extracto (CU-15) | «No hay cierre diario», aunque lo hubiera | Validada la titularidad, el cierre y las retenciones se leen como sistema |
| Cierre de billetera (CU-16) | Error interno. El control de retenciones no veía nada y pasaba en silencio | Titularidad explícita en el código; bloqueos, retenciones y solicitud se leen y escriben como sistema |
| Liberar una retención (CU-13) | «Esa retención no existe» | La retención se lee como sistema y después se valida que la billetera sea suya |

Retener ya funcionaba con el rol real, también para una compra a un aliado.

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
integrationTest --tests '*CU13CU15CU16RolReal*' → pruebas 5 fallos 0
test 175 · webTest 188 · contractTest 16 · testBarrido 4 · integrationTest 829 · fallos 0
```
- Artifact de capturas: ninguno, sin cambio visual.
- **Seguridad (90.6).** Amenaza: que leer como sistema muestre o cambie lo ajeno. Control: la titularidad se valida antes, en `CU15EmitirExtracto`, `CU16CerrarBilletera` y `CU13RetenerSaldo.cerrar`. Prueba: otra persona recibe rechazo en las cuatro operaciones y no cambia nada. Riesgo residual: la barrera pasa de la fila a esas validaciones.
- **Dinero (91.6).** No cambia ningún importe, asiento ni redondeo. No se tocó SQL ni políticas. Los saldos se comprueban antes y después contra el libro.

## No cubierto
- TEST, la app y PgBouncer.
- Certificado de saldo (`CU15.certificar`): no tiene ruta HTTP. Con el rol real fallaría y además no valida al titular; hay que resolverlo antes de publicarlo.
- N4 (QR entre personas) es de E1; N5 (límites) sigue sin confirmar.

## Desvíos del plan
- No hizo falta cambiar `CU13RetenerSaldo`, `ExtractoRepositorio`, `CierreRepositorio` ni `BloqueoRepositorio`.

## Riesgos residuales
- **Nadie completa el cierre.** `CU16CerrarBilletera.ejecutar` no tiene quien lo llame en el código del servicio: la persona ahora puede pedir el cierre, pero la solicitud queda en SOLICITADA.
- `ObligacionConAliadosSemillaRepositorioTest` puede fallar según el orden de las clases. Es anterior a este trabajo; se avisó a E1.

## Decisiones y ambigüedades
- La orquestadora escribió «cierre de periodo»; el hallazgo de T1 es el cierre de la billetera. Se corrigió ese.
- **A decidir (usuario u Operaciones):** quién completa el cierre de una billetera y cómo se devuelve el saldo.
