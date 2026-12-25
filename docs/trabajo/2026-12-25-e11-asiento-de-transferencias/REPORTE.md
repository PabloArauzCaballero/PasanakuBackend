> **AVANCE: 5 / 9 — 55,6 %.** Trabajo entregado a E15 (contabilidad y extracto), que lo integra y lo cierra.

# Reporte — La transferencia entre personas tiene su asiento (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h5`, sin PR propio
- Peldaño: `TESTED` en el servidor, `WRITTEN` en la pantalla.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La base no deja nacer una transferencia sin asiento (R-CTB-12); las viejas quedan como estaban | `*CU12Asiento*` | PASS |
| H1.S1.M2 | Persona a persona y persona a grupo, con la billetera de cada línea | ídem | PASS |
| H1.S1.M3 | Sin cuenta del plan responde AP-CU24-02 y no mueve plata | ídem | PASS |
| H1.S1.M4 | La misma clave, repetida o seis veces a la vez, deja un solo asiento | ídem | PASS |
| H1.S1.M5 | El reverso escribe el contra-asiento con las mismas billeteras | ídem | PASS |

## A medias
### H1.S2 — Lo que ve Contabilidad
- Qué anda: contrato 3.4.0, columna «Billetera» en la planilla y en el detalle del asiento; el servidor compila y pasa sus pruebas.
- Qué no anda: nada conocido.
- Qué falta exactamente: pruebas de pantalla y de la columna nueva de la planilla, y mirar el detalle del asiento en los tres anchos.
- Dónde quedó: esta rama; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M1 | DESCARTADO acá | E15 escribe el ADR; el código cita ADR-095, sin reservar |
| H2.S1.M2 | DESCARTADO acá | E15 corre la regresión completa y abre el PR |

## Evidencia
```text
$ integrationTest --tests '*CU14*' '*CU192*' '*CU12Asiento*'
pruebas 127 fallos 0
```
- Artifact de capturas: ninguno; el cambio visual no se miró.

## No cubierto
Regresión completa, `webTest`, `test:front`, los controles de `scripts/`, los generados y TEST. Dólares: sin cuenta del plan se rechazan, igual que la recarga.

## Desvíos del plan
El aviso de que el trabajo pasaba a E15 llegó con el servidor ya terminado. Se entrega en vez de rehacerlo.

## Riesgos residuales
- Las clases de jOOQ se generan de la base viva: una base local sin `auxiliar_id` no compila hasta reaplicar el esquema.
- Las transferencias viejas siguen sin asiento. Regularizarlas es decisión de Contabilidad.

## Decisiones y ambigüedades
| Tema | Supuesto | Confirma |
|---|---|---|
| Cuentas y auxiliar | 2.1.01 a 2.1.01, auxiliar por billetera | Contabilidad |
| Glosa | Fija: lo que escribió la persona no llega al mayor | E15 |
