> **AVANCE: 3 / 31 — 9,7 %.**

# Reporte — Contabilidad automática completa y extracto bancario (E15)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Matriz: [MATRIZ.md](./MATRIZ.md)
- Ramas: `claude/e15-contabilidad-extracto-20261225` (documentos) y `-h2` a `-h7` (un arreglo cada una). Sin PR: F1 da los turnos.
- Peldaño del trabajo completo: `DISCOVERED`; el extracto y los reportes no empezaron. El de cada arreglo, en la tabla.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | #976, #991, #1006, #1007 y el libro de E11 compilan juntos | `testClasses` | PASS |
| H1.S1.M2 | 15 asientos que proponen otros servicios, contra el plan real: 8 no entraban | `*CU24MatrizContableTest` | Ejecutado · `evidencia/matriz.txt` |
| H1.S1.M3 | Matriz con huecos y dudas, entregada a la orquestadora y a R1 | mensajes | Entregada |

## A medias
Todas están subidas, con pruebas dirigidas y controles del módulo en verde. Ninguna está aprobada por R1 sobre su punta ni fusionada.

### H2.S1.M1 — Comisión devengada (`-h2`, punta de la rama)
- Qué anda: el evento real entra al mayor, una vez, y devuelto deja cero.
- Qué no anda: nada conocido.
- Qué falta exactamente: aprobación de R1 sobre la punta y turno de PR.
- Dónde quedó: subida; peldaño `TESTED`.

### H2.S1.M2 y M3 — Entrega y cobertura en la billetera (`-h4`, punta de la rama)
- Qué anda: el caso reproducido, la cobertura, el orden inverso, la carrera y las entregas viejas.
- Qué no anda: `deuda_abonada` no mueve billetera; hoy nadie la llama.
- Qué falta exactamente: aprobación final de R1 (sobre 650650ec2 no encontró P0 ni P1) y regresión completa; la última fue sobre 5c0299782.
- Dónde quedó: subida; peldaño `TESTED`.

### H2.S1.M4 y M5 — Período contable (`-h3`, 9d2923c58)
- Qué anda: asignación, mes cerrado, cierre simultáneo, asientos viejos ubicados por fecha y cierre frenado si hay sueltos (R-CTB-20). `CU24` 67 pruebas y `CU100` 21, 0 fallos.
- Qué no anda: el ERP muestra ese rechazo sin mensaje propio (pedido a E14).
- Qué falta exactamente: revisión de R1 y correr los cierres junto con la rama de E14.
- Dónde quedó: subida; peldaño `TESTED`.

### H2.S1.M6 — Asientos de negocios (`-h6`, dcad30394)
- Qué anda: compose, guardia de arranque y controles del módulo.
- Qué no anda: no completa las compras que ya quedaron sin asiento.
- Qué falta exactamente: revisión, y el valor real en TEST.
- Dónde quedó: subida; peldaño `TESTED`.

### H2.S1.M7 — Reembolso por QR (`-h7`, 570fd9df3)
- Qué anda: vuelve al saldo de la persona, una vez, con su asiento.
- Qué no anda: los reembolsos viejos no se devuelven solos.
- Qué falta exactamente: la respuesta del usuario y revisión. Depende de E6.
- Dónde quedó: subida; peldaño `TESTED`.

### H2.S1.M9 — Transferencia (`-h5`, 3eb8698e8)
- Qué anda: entre personas y a un grupo, sostenido por la base (R-CTB-19). 168 pruebas, 0 fallos.
- Qué no anda: nada conocido.
- Qué falta exactamente: revisión de R1. El caso en dólares no se ejecutó.
- Dónde quedó: subida; peldaño `TESTED`.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M8 | TODO | Nada: `aportes` marca EJECUTADO al aprobar; tiene que esperar el aviso `reembolso_aplicado` de E6 |
| H2b.S1 | TODO | Nada para el motor. Las cuentas, D1 a D10 de la matriz: Contabilidad |
| H3.S1 | TODO | El PR del libro de E11 |
| H4.S1 y H4.S2 | TODO | La pieza de CSV y PDF de E16, en revisión de R6 |
| H5.S1 | TODO | El PR del libro de E11 |
| H6.S1 | TODO | Lo anterior |

## Evidencia
Salidas en `evidencia/matriz.txt` y `evidencia/primer-pase.txt`.
```text
dev hoy: cuota 500, entrega 500, reembolso 200 -> la billetera del grupo quedo en 300.00 (esperado 0.00)
```
- Regla 91.6: asientos y sumas, en `primer-pase.txt`. Idempotencia: mismo evento, y otro evento por el mismo hecho, un solo asiento. Reversa de la comisión: cada cuenta en cero. Redondeo: estos arreglos no dividen importes.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Kafka real, la cola muerta y los servicios juntos.
- TEST: nadie corrió ahí las consultas ni confirmó `CONSUMO_DE_SOCIOS_HABILITADO`.
- Las filas marcadas «L» en la matriz están leídas, no ejecutadas.

## Desvíos del plan
- La orquestadora partió el trabajo en dos pases y pidió un PR por hecho.
- La transferencia iba a salir de E11. Su versión rechazaría toda transferencia a un grupo abierto por la app, porque esas billeteras no declaran cuenta. Va una propia, con su regla en la base; su auxiliar por línea queda para el segundo pase.
- Dije que faltaba un auxiliar por persona. Ya existe: es `movimiento_billetera`. Lo que falta es comprobar cada día que su suma sea la del mayor.

## Riesgos residuales
- El cierre del ERP lee los totales antes de cerrar: un asiento que entra en el medio queda en el mes cerrado sin estar en el total sellado. Avisado a E14.
- Nada impide cerrar un mes que todavía no terminó. Avisado a E14.
- Un grupo que ya volvió a gastar plata entregada no se puede completar solo. La consulta lo lista; la alarma falta (H3).
- La cuenta por cobrar de comisiones no baja al cobrarlas.

## Decisiones y ambigüedades
| Tema | Supuesto tomado | Confirma |
|---|---|---|
| A dónde vuelve una cuota pagada por QR | Al saldo de la persona | El usuario, antes de TEST |
| Quién paga el costo del proveedor de pagos; operar en dólares | La empresa; no | El usuario |
| Quién revisa la consulta y enciende `COMPLETAR_BILLETERAS_HABILITADO` | Una persona de Contabilidad | Contabilidad |
| Hecho de un mes ya cerrado | Va al primer período abierto | Contabilidad |
| D1 a D5, D7 y D8 de la matriz | Sin implementar | Contabilidad |
