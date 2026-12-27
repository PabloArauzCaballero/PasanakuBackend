# Plan — Un solo pase a TEST: tandas cuatro y cinco (y sexta) en la guía y los guiones

- Fecha: 2026-12-27 · Repo: PasanakuBackend · Rama: `claude/f1-guia-pase-unico-20261227` · Predecesor: guía `9d0b6cf4c`
- Resultado observable: quien opera TEST hace un solo pase con la hoja corta; los guiones hacen todo lo que un guion puede hacer.
- Kill-test: `bash ensayo/datos.sh 2cb096d08 <código>` pierde filas, o `piezas` da PARAR, o falta una variable en la lista.
- Código: `d2060b89a` (quinta tanda). `guiones/PASE` se fija al final, con el SHA de `dev`.

## Alcance
- IN: `docs/trabajo/2026-12-25-d1-pases/` y esta carpeta.
- OUT: código de producto, servidor de TEST, ramas `test`, `dev`, `main`.
- Apagados: retiros de negocios, completar billeteras, pago automático, avisos de recarga del banco y proveedor de desembolso.

## H1 — La guía y los guiones llevan el código nuevo
**CA:** dado el código nuevo, cuando la persona corre las etapas, entonces ningún paso de las tandas queda a mano salvo cargar en Coolify.
**DoD:** servidor simulado con sus baterías, sin `MAL`; extraer.py sin error.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Lista única de variables | toda variable nueva obligatoria u apagada está en VARIABLES.md y en `cargadas` | comparación con el compose | HECHO |
| H1.S1.M2 | Cuentas del almacén por guion | `cuentas` las crea y comprueba | salida del simulado | HECHO |
| H1.S1.M3 | Consultas previas y posteriores | cada diagnóstico corre en su etapa y frena | simulado + base real | HECHO |
| H1.S1.M4 | Aviso de cuentas salteado una sola vez | repetir `desplegar` no lo repite | dos corridas | HECHO |
| H1.S1.M5 | Piezas, memoria del servidor, apagados y vuelta atrás | `piezas` da SEGUIR sobre el código | salida pegada | HECHO |
| H1.S1.M6 | Hoja corta y aviso al día | sin fechas ni pasos viejos | lectura | A MEDIAS: falta que `fijar.sh` ponga el código final y el aviso de «sin código» |
| H1.S1.M7 | Sumar la sexta tanda | su diferencia está en la guía | `git diff` de la rama | DESCARTADO: la coordinadora la dejó para después |
| H1.S1.M8 | Rehacer los pasos para `test` ya movido (#1209) | la guía no da PARAR por la fusión ya hecha | servidor simulado | HECHO |

## H2 — Ensayo y memoria
**CA:** ida y vuelta desde `2cb096d08` sin perder filas; memoria de identidad medida.
**DoD:** salidas de `datos.sh` y de `todo.sh` en `evidencia/`.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Datos ida y vuelta | 0 tablas pierden filas | `datos.sh` | HECHO |
| H2.S1.M2 | 17 servicios ida y vuelta | sanos en las tres fases | `todo.sh` | HECHO |
| H2.S1.M3 | Memoria de identidad | cifra libre bajo carga | `docker stats` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| La sexta tanda llega tarde | habrá que sumar su diferencia | revisar `git diff` al llegar |
| Sin servidor real | pasos no probados contra Coolify | dobles, y se declara |


## H3 — Levantar TEST caído (encargo de la coordinadora, 27/12)
**CA:** con TEST caído y `test` ya movido, la guía averigua el estado y levanta TEST sin saltear controles.
**DoD:** batería `caido.sh` y `cortes-esquema.sh`.

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Paso 0 de solo lectura con tres caminos | distingue esquema viejo, nuevo y base caída | `caido.sh` | HECHO |
| H3.S1.M2 | `cerrar` y `desplegar` con TEST caído y `test` movido | terminan en SEGUIR con respaldo probado | `caido.sh` | HECHO |
| H3.S1.M3 | Esquema cortado a la mitad | al repetir queda bien | `cortes-esquema.sh` | HECHO |
