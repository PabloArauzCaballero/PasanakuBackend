> **AVANCE: 1 / 9 — 11,1 %.**

# Reporte — Sexta tanda hacia `dev`

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-ensayo-sexta-20261227` (local `union-seis`), sobre `dev` `84c61c883`. Sin PR.
- Peldaño: `TESTED` en el backoffice salvo una prueba; `RUNS` en el resto: compila y el esquema aplica sobre datos. La integración entera no corrió.
- Unidas: contabilidad `fc4dc57cd`, links `a3c9df22e`, tableros `9d5c52659`, roles `ed74a9484`. Faltan dinero y erp. El corte es a las 19:00 de Bolivia.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Ensayo de unión de contabilidad `f50a901690`, links `a27ae66ba5`, roles `b94998bc5a` y tableros `ffe3086b45` | `generateJooq`, `testClasses`, `yarn turbo run typecheck lint` sin Flutter, `aplicar.sql` | PASS: `testClasses` salida 0; el esquema se aplica dos veces sobre una base con el de la quinta. El lint del backoffice falló por dos archivos de 201 y 204 líneas y quedó corregido |

## A medias
### H1.S1 — Unión de las ramas
- Qué anda: las cuatro ramas de arriba compilan juntas; typecheck y lint sin Flutter 23/23; `aplicar.sql` y semillas sobre una base con datos; backoffice 2590 de 2591.
- Qué no anda: los de roles (criterios de CU-19, CU-33, CU-52 y CU-161; un hueco de matriz negativa; dos consultas concatenadas en pruebas; la prueba que espera 19 actos de gobierno y hay 21) y las cifras de la bóveda en los planes.
- Qué falta exactamente: la punta corregida de roles, dinero y erp, ajustar las cifras, el PR en borrador y la CI.
- Dónde quedó: en la rama del ensayo, subida, compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M1 a M4 | TODO | La unión final; el PR pide visto y CI en verde |

## Planes de otras ramas con filas abiertas
No son de esta unión y no se cambiaron. Los señala el control de cierre:
- `2026-12-27-cierre-contabilidad`: H1.S1.M2 (la decide el dueño) y H1.S1.M6 (espera la lista de P3 de la coordinadora).
- `2026-12-25-e5-soporte`, ya en `dev`: H7.S2.M5 (conectar con `publicidad` y el núcleo reales).
- `2026-12-25-e15-contabilidad-extracto`: sin `REPORTE.md` propio; sus filas de cierre remiten al de `cierre-contabilidad`.

## Evidencia
Sin archivo aparte: es un ensayo local. Se repite entero sobre las puntas finales.

## No cubierto
- Pruebas unitarias, de integración y E2E de la unión. La app Flutter.

## Desvíos del plan
- Se corrigieron en la unión cosas de las ramas: `movimiento_contable.auxiliar_id` no estaba declarada para bases existentes, faltaban
  el cliente Dart de identidad y tres ejemplos del simulado, y dos archivos pasaban de 200 líneas.

## Riesgos residuales

- Con la bandera de retiros de negocio apagada, una orden `EN_PROCESO` que el banco no conoce queda retenida: no se cancela sola y hay que resolverla a mano.
- Las cuatro ramas, cada una sola, tienen `verificar_*.py` en rojo. La lista por rama se envió a la coordinadora.

## Decisiones y ambigüedades
- Lo generado se vuelve a generar sobre la unión; no se elige una versión a mano.
