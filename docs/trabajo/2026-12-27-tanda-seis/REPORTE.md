> **AVANCE: 1 / 9 — 11,1 %.**

# Reporte — Sexta tanda hacia `dev`

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: `union-seis`, local y sin subir, sobre la quinta (`d2060b89a`).
- Peldaño: `RUNS` para el ensayo: el Java compila entero y el typecheck y el lint pasan, sin Flutter. No se corrieron pruebas de integración ni E2E.
- Es un ensayo con puntas provisorias. Las cuatro ramas ya avanzaron; la unión final usa las puntas de las 19:00 de Bolivia.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Ensayo de unión de contabilidad `f50a901690`, links `a27ae66ba5`, roles `b94998bc5a` y tableros `ffe3086b45` | `generateJooq`, `testClasses`, `yarn turbo run typecheck lint` sin Flutter, `aplicar.sql` | PASS: `testClasses` salida 0; el esquema se aplica dos veces sobre una base con el de la quinta. El lint del backoffice falló por dos archivos de 201 y 204 líneas y quedó corregido |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 a M5 | TODO | La punta estable de cada rama, a las 19:00 de Bolivia |
| H1.S2.M1 a M4 | TODO | La unión final; el PR pide visto y CI en verde |

## Evidencia
Sin archivo aparte: es un ensayo local. Se repite entero sobre las puntas finales.

## No cubierto
- Pruebas unitarias, de integración y E2E de la unión. La app Flutter.
- La actualización de una base **con datos**: se probó con el esquema y las semillas.

## Desvíos del plan
- Se corrigieron en la unión cosas de las ramas: `movimiento_contable.auxiliar_id` no estaba declarada para bases existentes, faltaban
  el cliente Dart de identidad y tres ejemplos del simulado, y dos archivos pasaban de 200 líneas.

## Riesgos residuales

- Con la bandera de retiros de negocio apagada, una orden `EN_PROCESO` que el banco no conoce queda retenida: no se cancela sola y hay que resolverla a mano.
- Las cuatro ramas, cada una sola, tienen `verificar_*.py` en rojo. La lista por rama se envió a la coordinadora.
- La rama del ensayo es local: si el contenedor se pierde, se rehace.

## Decisiones y ambigüedades
- Lo generado se vuelve a generar sobre la unión; no se elige una versión a mano.
