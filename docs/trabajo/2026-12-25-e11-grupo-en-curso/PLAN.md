# Plan — E11: un grupo iniciado se ve en curso (condición 225)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`servicios/grupos`) · Predecesor: ninguno
- Rama: `claude/e11-libro-asientos-20261225-h21` · CU-69 y tableros de negocio
- Resultado observable: el detalle de un grupo dice si ya empezó, y los tableros cuentan a las personas y el dinero de los grupos que empezaron.
- Kill-test: iniciar un grupo por el camino real y leer su detalle y los indicadores. Antes del cambio el detalle no lo dice y los indicadores suman cero.

## Descubrimiento (hechos, con ruta)
| # | Hecho | Dónde |
|---|---|---|
| D1 | Iniciar deja al grupo en `CONFORMADO` con el periodo 1 abierto, y ningún código lo pasa a `EN_CURSO` | `CU69IniciarGrupo`, `CalendarioDelGrupoRepositorio` |
| D2 | La app traduce `CONFORMADO` como «Completo, listo para empezar» | `textos_detalle_del_grupo.dart:23` |
| D3 | `RetiroRepositorio.cicloDe` ya sabe si un grupo arrancó mirando los periodos: se usa el mismo criterio | `RetiroRepositorio:200` |
| D4 | Usuarios activos y volumen comprometido cuentan solo `EN_CURSO` y `ACTIVO` | `IndicadoresComercialesRepositorio:27` y `:114` |

## Alcance
- IN: un dato nuevo y optativo en el detalle; los dos indicadores.
- OUT: cambiar el estado del grupo (muchas consultas de dinero tratan `CONFORMADO` como en marcha); el texto de la app (E2); recalcular tableros ya publicados.
- Ambigüedades: ninguna; la orquestadora decidió informar el dato y no tocar el estado.

## H1 — El servidor dice que el grupo empezó
**CA:** Dado un grupo que se inició, cuando una persona abre su detalle o se calculan los tableros, entonces figura empezado y se cuenta.
**DoD:** `:servicios:grupos` completo en verde. **Estado:** HECHO

### H1.S1 — Detalle e indicadores
**CA:** no cambia ningún estado ni ningún campo existente. **DoD:** la regresión de `grupos`. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Medir con datos si los indicadores dejan afuera a los iniciados | La prueba nueva sale en rojo antes del arreglo | `integrationTest --tests '*CU69CicloRolReal*'` FAIL | HECHO |
| H1.S1.M2 | `iniciado` en el detalle | Falso antes de iniciar, verdadero después | la misma, PASS | HECHO |
| H1.S1.M3 | Usuarios activos y volumen cuentan a los iniciados y no a los completos sin empezar | Suma exacta | la misma, PASS | HECHO |
| H1.S1.M4 | Regresión y verificadores | 0 fallos | `:servicios:grupos:check integrationTest webTest contractTest` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Los tableros dan un salto el día del despliegue | Se lee como crecimiento | Avisar a E16 y decirlo en el PR |
