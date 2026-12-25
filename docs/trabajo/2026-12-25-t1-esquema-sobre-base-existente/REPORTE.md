> **AVANCE: 3 / 3 — 100 %.**

# Reporte — CI prueba el esquema sobre una base que ya existe (T1)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225` · Revisa: R4
- Peldaño de evidencia alcanzado: `VERIFIED` en local. Falta verlo correr en CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Una base de dev y una de test se actualizan dos veces, con sus datos | `bash scripts/ci/esquema_sobre_base_existente.sh <commit>` | PASS, un minuto cada una |
| H1.S1.M2 | Ocho roturas a propósito dan rojo con el motivo; 2bbc3f7f8 (la punta de #1007 que halló R4) da rojo y 6243b993f, su corrección, verde | lo mismo | ver evidencia |
| H1.S1.M3 | Paso en `boveda-y-esquema.yml` | — | YAML válido |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
índice único que las filas viejas no cumplen   ERROR: could not create unique index · Key (idioma)=(es-BO) is duplicated
columna que no existe                          ERROR: column does not exist
columna obligatoria sin valor por omisión      falta: columna identidad.usuario.ensayo_obligatoria … NOT NULL
un DELETE dentro del esquema                   habia 3, quedan 1 · actualizar la base perdio filas
CHECK ampliado solo en el CREATE TABLE         (directo) base nueva … 'ENSAYO', 'ACEPTADA' · base actualizada … 'ACEPTADA'
permiso que la base vieja conserva             sobra: permiso identidad.usuario de svc_erp => DELETE
restricción o disparador retirados del modelo  sobra: … ck_reemplazo_participante_estado · … tg_transaccion_billetera_hash
2bbc3f7f8 sobre dev                            (directo) column "orden_inversion_id" … does not exist
```
- Artifact de capturas: ninguno: sin cambio visual

## No cubierto
- Los datos son los de desarrollo (unas 2000 filas): una tabla vacía ahí no prueba nada sobre sus filas.
- Compara cada pieza con su definición y sus permisos (tablas, columnas, esquemas, vistas, secuencias y funciones). No
  compara comentarios, privilegios por omisión ni el contenido de los catálogos.
- No se agregó la rama `main` al paso: la actualización desde ahí la está corrigiendo D1.

## Desvíos del plan
ninguno

## Riesgos residuales
- Retirar una tabla o borrar filas a propósito da rojo. Es intencional, pero hoy no hay cómo declararlo: cuando haga
  falta, se agrega una excepción con motivo.

## Decisiones y ambigüedades
- Que sobre una restricción, un disparador, un índice único, un permiso, una política o una función es falla (R4 en #1069):
  la base vieja se comportaría distinto. Una columna, un índice común o una tabla retirados pueden quedar.
- Dos caminos: `despliegue/aplicar-esquema.sh`, que es el del servidor y el que manda, y `aplicar.sql` directo, que
  detecta una columna o un CHECK sin declarar para bases viejas. El caso de R4 solo falla por el segundo.
- Une el guion de E3 (comparar contra una base nueva) con el de datos y conteo de filas: queda uno solo.
