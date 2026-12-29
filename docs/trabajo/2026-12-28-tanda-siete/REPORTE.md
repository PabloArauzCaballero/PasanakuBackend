# Reporte — séptima tanda a `dev`

> **AVANCE: 2 / 5 — 40 %.**

- Fecha: 2026-12-28 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-ensayo-septima-20261227`
- Peldaño: compila (3). La CI completa todavía no corrió.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Unidas: tableros `4b6ec70791` y `9367b6448a`, links `6bc3095ee`, ramas `1250198089`, ERP `82f52dd3fc`, recorridos `57eb30c560`, dinero `290c6a3e5e`, roles `adb1cd2f85`, contabilidad `0a95902580`, avisos `582feec2d8` | `git grep -E "^<<<<<<< "` | sin resultados |
| H1.S1.M2 | La unión compila | `./gradlew testClasses` | salida 0 |

## A medias
### H1.S1.M3 — Pruebas locales
- Qué anda: verificadores menos `test_entradas_de_pruebas.py`; compilación.
- Qué no anda: `registrar_esquemas.py extraer` falla por tres eventos `publicidad.reclamo_de_entrega_*` (carga armada a mano).
- Qué falta: contratos, barrido, app y backoffice sobre la unión final; el arreglo de la sesión de roles.
- Dónde quedó: rama del ensayo; compila.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | la corrida del PR |
| H1.S1.M5 | TODO | visto bueno de las revisoras y CI en verde |

## Choques resueltos en la unión
- La alarma de cargo bajo su mínimo pasa a `ALR-79` (`ALR-78` es la de huella de documento).
- Versiones: `cumplimiento` 4.1.0, `publicidad` 5.11.0, `nucleo-financiero` 3.56.0, `identidad` 2.44.0.
- Movimientos de billetera: quedan juntos la descripción y el período con paginación.
- `PUBLICIDAD_RECLAMOS_HABILITADOS` entra al generador de compose, apagada.
- Criterios agregados a CU-31, CU-32 y CU-80; dos pruebas de CU-32 renombradas, sin cambiar aserciones.

## Evidencia
```text
./gradlew testClasses -q --continue  -> 0
git grep -l -E "^(<<<<<<< |>>>>>>> )" -> vacío
```

## No cubierto
E2E, iOS, pila completa levantada.

## Desvíos del plan
ninguno

## Riesgos residuales
Cuatro puntas (roles, contabilidad, tableros «Anular», avisos) siguen en revisión.

## Decisiones y ambigüedades
Los números de alarma y de versión los elegí yo; las sesiones dueñas deben usar estos.
