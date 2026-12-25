> **AVANCE: 14 / 15 — 93,3 %.**

# Reporte — Pantallas: por qué no puedo salir del grupo y qué me corresponde al terminar (E11)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e11-libro-asientos-20261225-h15`, sobre -h14 y con #983 (soporte) unida
- Peldaño de evidencia alcanzado: `TESTED`. Las pantallas se probaron contra dobles del contrato, no contra los servicios reales.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 y M2 | Quien no puede salir ve por qué, cuánto debe, el botón para pagar y el de soporte | `test/pasanaku/retiro_con_cuota_vencida_test.dart` | PASS |
| H1.S1.M3 | El resultado de un grupo no aparece al abrir otro | la misma | PASS |
| H1.S1.M4 y M5 | Antes de confirmar ve cuánto se le devolvería, por qué y desde cuándo, sin prometer un día; si la cuenta cambió, la ve de nuevo | la misma | PASS |
| H2.S1 | «Lo que te toca»: importe, motivo y estado de cada pago, solo lo propio; se llega desde Grupos | `test/pasanaku/lo_que_me_corresponde_test.dart` | PASS |
| H3.S1.M1 a M3 | Tesorería ve los pagos que esperan y por qué; ningún botón mueve plata | `repartos-por-revisar.spec.ts` | PASS |
| H3.S1.M4 | Tesorería ve los grupos que no cerraron en cero o esperan un asiento | `cierres-por-revisar.spec.ts` | PASS |
| H4.S1.M1 | Regresión | ver Evidencia | PASS |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S1.M2 · PR | BLOQUEADO | Que entren -h14 y #983, y el turno de F1 |

## Evidencia
```text
bash apps/movil/scripts/test_front.sh                      2164 pruebas, todas en verde
flutter test test/a11y test/goldens                        524 en verde
flutter analyze                                            sin observaciones
ng test (backoffice)                                       1876 + 110 de accesibilidad, 0 fallos
ng lint · ng build                                         sin observaciones
playwright e2e/visual-carril-b.e2e.ts -g repartos          6 de 6 (tres anchos, dos temas), miradas
```
- 2026-12-25 17:01 UTC, con -h14 y -h17 (15d872bfd) unidas: compila el Java de todos los servicios; `aportes` 699 y `nucleo-financiero`
  1350 pruebas, 0 fallos. No cambió ningún archivo de la app ni del backoffice: valen sus resultados de arriba.
- Artifact de capturas: ninguno todavía. Se miraron en local; se adjuntan al PR cuando se abra.

## No cubierto
- App y backoffice contra los servicios reales.
- `inventario_test` de capturas sigue en rojo por tres rutas de soporte que faltan declarar en #983. Avisado a su dueña.
- La app en un teléfono.
- `conversaciones` no pasa el control de formato en la versión de #983 que lleva esta rama. #983 cambió después: se ve al unirla de nuevo.

## Desvíos del plan
- Se sumó la segunda lista de Tesorería (H3.S1.M4): el servidor ahora informa los grupos que no cierran en cero.

## Riesgos residuales
- Esta rama lleva #983 adentro. Si #983 cambia antes de entrar, se une de nuevo y vale lo de su dueña.

## Decisiones y ambigüedades
- «En camino» dice que puede tardar unos minutos, sin prometer una hora: el pago lo hace un trabajo que corre cada diez minutos.
