> **AVANCE: 3 / 6 — 50 %.**

# Reporte — Corrida 10: el extracto de cuenta sobre la base de dinero

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama(s): `claude/e15-contabilidad-extracto-20261225-h23` y `-h25`; hoy dentro de la base común de la última unión
- Peldaño de evidencia alcanzado: `RUNS` para la unión entera; el extracto y el cierre, `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Servidor, web y app unidos, sin choques pendientes | `./gradlew testClasses` · `scripts/regenerar.sh --rapido` | PASS |
| H1.S1.M2 | El esquema aplica en una base vacía y las semillas dos veces | pasos 7 a 11 del trabajo «base» de CI | PASS, ver Evidencia |
| H1.S1.M3 | Un período anterior a la cuenta no se emite y dice qué día se abrió | `integrationTest --tests '*CU15CuentaNueva*'` | PASS, 0 fallas |

## A medias
### H1.S1.M4 — Suites de los servicios tocados, en la punta final
- Qué anda: las suites web de `nucleo-financiero` (244) y `aportes` (169), con 0 fallas en `c6bdf535b`.
- Qué no anda: la suite entera de `nucleo-financiero` tuvo pruebas en rojo en esa unión, por pruebas que quedaron a medias al juntar ramas. Se corrigen en la unión final.
- Qué falta exactamente: correr todas las suites sobre la punta final y pegar sus números.
- Dónde quedó: compila; la unión final la arma la sesión que coordina las corridas.

### H1.S1.M5 — Frontend
- Qué anda: `lint`, `typecheck`, pruebas y accesibilidad pasaban con el extracto solo, sobre #1162.
- Qué no anda: en `c6bdf535b` la app no compila por un nombre repetido con el cliente generado, y hay pruebas del backoffice en rojo.
- Qué falta exactamente: repetir todo en la punta final, con las goldens regeneradas una sola vez.
- Dónde quedó: el arreglo de la app existe y entra en la unión final.

### H1.S1.M6 — Sumar las demás piezas
- Qué anda: #995, #1076, la 203, la 219, los tableros y el ERP están unidos y compilan.
- Qué no anda: no se corrió la suite completa con todas las piezas juntas.
- Qué falta exactamente: las piezas que llegan después de `c6bdf535b`, que ya no se unen en este trabajo.
- Dónde quedó: en la base común.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguna | — |

## Evidencia
```text
$ ci_base.sh sql (los pasos del trabajo «base»)
prueba de humo: 190 OK de 190 declaradas · 0 problemas
semillas 1: 0 · semillas 2: 0 · dev 1: 0 · dev 2: 0
```
- Artifact de capturas: ninguno todavía; la pasada visual va después de esta unión.

## No cubierto
Android e iOS sin compilar en este entorno. El extracto con servicios reales lo probaron otras sesiones, no esta.

## Desvíos del plan
La unión final pasó a otra sesión; este trabajo cierra con lo que quedó en la base común.

## Riesgos residuales
Una suite completa sin correr puede esconder fallas entre ramas que por separado pasaban.

## Decisiones y ambigüedades
Una persona con la cuenta suspendida no baja su extracto y se le dice que lo pida a Soporte. Falta que lo confirme el dueño.
