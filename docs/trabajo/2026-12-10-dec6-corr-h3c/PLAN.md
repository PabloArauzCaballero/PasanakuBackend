# Plan — dec6 · plan-correcciones H3.S4 y H3.S5 (filas abiertas)

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: `2026-11-21-plan-correcciones` (PLAN.md es la fuente de las filas), `2026-12-10-dec5-correcciones-impares` (H3.S4.M2 ya HECHO)
- Resultado observable: las filas H3.S4.M1, M3–M6 y H3.S5.M1–M3 cierran contra su CA con evidencia literal, o quedan `A MEDIAS` con el detalle exacto.
- Kill-test: la prueba dirigida de cada fila en rojo antes del cambio y en verde después.
- Rama: `claude/dec6-corr-h3c-20261210` desde `origin/dev`, con merge de `dec5-correcciones-impares` y `dec5-correcciones-pares`.

## Alcance
- IN: servicios `grupos`, `identidad`, `kyc`, `cumplimiento` (lo que exija cada fila), su contrato OpenAPI, modelo/DDL generado, catálogos generados, pruebas.
- OUT: apps móviles / iPhone, proveedores reales de identidad, parámetros financieros sin fuente (97.5.4), acciones sobre TEST/producción (DROP de datos, despliegues), `gradlew.bat` (diferencia solo de finales de línea del entorno, no se toca ni se commitea).

## Supuestos (a confirmar con Pablo; regla 00 §1.7)
Se registran en el REPORTE con el detalle. Cada uno se implementó con la opción recomendada.

## Filas
| ID | Fila origen | CA | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | H3.S4.M6 (eliminar condonación por voto y cesión) | `CONDONACION`/`EXPULSION`/`CAMBIO_*` no existen en contrato, modelo ni código | `grep` + suite `grupos` | HECHO |
| H2.M1 | H3.S4.M5 (votaciones solo reemplazo y disolución) | Solo `TRASPASO_CUPO` y `DISOLUCION` se pueden proponer; sin quórum no se aprueba | CU63 test + test de tipo retirado | A MEDIAS |
| H3.M1 | H3.S4.M4 (retiro voluntario) | Quien no cobró recupera lo aportado al cierre; quien cobró no se retira sin resolver deuda | prueba de CU65 | HECHO |
| H4.M1 | H3.S4.M1 (ingreso solo por invitación) | Sin invitación no se entra; requisitos incompletos → 422 con motivo | pruebas web | HECHO |
| H5.M1 | H3.S4.M3 (sorteo verificable) | Cualquier participante recalcula el orden | salida del verificador | HECHO |
| H6.M1 | H3.S5.M1 (puerto VerificadorDeIdentidad) | tres niveles | prueba | HECHO |
| H7.M1 | H3.S5.M2 (retiros automáticos) | normal sale solo; con alerta queda retenido | prueba | TODO |
| H8.M1 | H3.S5.M3 (detección UIF) | caso sintético → alerta, caso, reporte | prueba | TODO |

## Supuestos registrados (a confirmar con Pablo)
1. H3.S4.M1 — la postulación directa se cierra por un interruptor del servidor (true por omisión) y el canje de invitación es la única entrada; el reglamento se exige al firmar, no en el canje.
2. H3.S4.M4 — quien debe no se retira (422); quien no cobró en grupo en curso libera el cupo ya y cobra al cierre del ciclo; «cierre del ciclo» = grupo en estado terminal o todos sus periodos liquidados/cerrados/cancelados.
3. H3.S4.M5/M6 — el grupo solo vota reemplazo y disolución; el participante que sale en un reemplazo vota con su peso.
4. H3.S5.M1 — sin proveedor contratado el adaptador manda todo a la bandeja; el automático nunca rechaza.
