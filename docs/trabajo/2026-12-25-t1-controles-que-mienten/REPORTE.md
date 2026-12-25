# Reporte — Controles que daban verde sin haber mirado

> **AVANCE: 5 / 5 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/t1-permisos-reales-20261225-h17`
- Peldaño de evidencia alcanzado: `TESTED`. Falta CI, y dos guiones que no se pudieron ejecutar acá (ver No cubierto).

## Los que mentían
| Dónde | Cuándo daba verde sin mirar | Ahora |
|---|---|---|
| `ci.yml`, paso que decide si se prueba el portal | git no podía comparar los commits: se leía «no cambió nada» | rojo |
| `boveda-y-esquema.yml`, inventario y límites | si alguien borraba el guion, sólo un aviso | rojo |
| `inventario_endpoints.py` | su propia autoprueba estaba rota y nadie la corría: no veía un controlador fuera de `web/` ni la anotación con el nombre completo | los ve, y CI corre la autoprueba |
| `verificar_contratos_limites.py` | un contrato nuevo sin límites en otro servicio sumaba a una lista de 88 que no bloquea | cada servicio tiene su tope, y sólo puede bajar |
| `sin_capturas.sh` | un patrón roto se leía como «no hay capturas» | rojo |
| límites, criterios, matriz negativa, rol real, pruebas web, inventario, eventos y rutas del frontend (con y sin `--app`); estados del frontend | la carpeta que recorren estaba vacía o había cambiado de nombre | rojo y lo dice |
| `verificar_identidad_local.py` | sin `servicios/` seguía viendo 642 archivos y se daba por hecho | exige haber visto el código Java |
| `esquema_sobre_base_existente.sh`, el comparador (lo encontró R4) | no veía un permiso dado a `PUBLIC`, una política con los paréntesis en otro lugar, las particiones, los tipos, el dueño ni los permisos por omisión | los ve todos |
| `verificar_en_telefono.sh` | no se armó el resumen o no se probó ninguna fila | sale 5 |
| `probar_concurrencia.sh` | fallaban los dos débitos: saldo y libro coincidían en 100 | exige que hayan entrado los dos |
| `comparar_esquemas.sh` y el ensayo de actualización | mostraba la diferencia o las filas perdidas y salía 0 | sale distinto de 0 |

Los otros usos de `| grep -q` y `| head` se miraron uno por uno: o no tienen `pipefail` y el que decide es `grep`, o sólo recortan lo que
se muestra. El de `probar_guardia.sh:277` puede dar un rojo de más, nunca un verde de más.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La lista de arriba | lectura y fallas puestas a mano | — |
| H1.S1.M2 | 39 fallas puestas, 39 vistas; queda como paso `6b7` de CI | `python3 scripts/test_controles_en_rojo.py` | PASS |
| H1.S1.M3 | `esquema_sobre_base_existente.sh --comparar` es el único comparador; el del ensayo lo llama | `bash scripts/ci/test_esquema_comparar.sh` | PASS, 31 casos |
| H1.S1.M4 | Un número de alarma con dos nombres es rojo | `contractTest --tests '*AlarmasConUnSoloNombre*'` | PASS; con una constante puesta a propósito, FAIL |
| H1.S1.M5 | `antes_de_subir.sh` corre los 26 controles sin base y los ejemplos contra su contrato | `bash scripts/antes_de_subir.sh` | PASS; con un ejemplo roto, FAIL |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
$ python3 scripts/test_controles_en_rojo.py
PASS boveda · enlace roto
PASS limites · uno nuevo en otro servicio
PASS inventario · controlador fuera de web/
PASS capturas · patron roto
PASS portal · commit que no existe
PASS verificar_rol_real · sin nada que mirar
...
39 fallas puestas, 0 sin ver

$ bash scripts/ci/test_esquema_comparar.sh
PASS iguales: verde
PASS columna de mas: rojo
PASS restriccion con otra lista: rojo
PASS indice que falta: rojo
PASS disparador apagado: rojo
PASS politica mas amplia: rojo
PASS seguridad por fila apagada: rojo
PASS cuerpo de una funcion: rojo
PASS permiso de tabla: rojo
PASS permiso de columna: rojo
PASS permiso a cualquiera: rojo
PASS politica con los parentesis movidos: rojo
PASS particion sin seguridad por fila: rojo
PASS la misma lista, creada de otra manera: verde
...

Con el comparador ya estricto, desde las bases que existen:
OK · una base de e74ddb1b6 (test) se actualiza dos veces por los dos caminos, sin perder filas, y queda igual que una nueva.
OK · una base de b5a47bbe8 (dev) se actualiza dos veces por los dos caminos, sin perder filas, y queda igual que una nueva.

Con una constante PRUEBA = "ALR-03" puesta en el código:
Expecting empty but was: ["Relevo.PRUEBA usa ALR-03, que es «cola_detenida»"]
```
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- El comparador no mira los datos, los comentarios, los parámetros de la base (`ALTER DATABASE … SET`) ni los roles.
- `verificar_en_telefono.sh` necesita un teléfono: se probó sólo su decisión final, con cuatro resúmenes.
- `probar_concurrencia.sh` no se ejecutó: usa tablas sin esquema y no corre en CI ni en ningún otro guion.
- `arranque_completo.sh` y `comparar_esquemas.sh` no se ejecutaron enteros: hace falta el entorno del ensayo. Se probó la comparación a
  través de un `psql` dentro de un contenedor, que es como la llama.
- `failOnNoDiscoveredTests = false` en Gradle: un servicio sin pruebas de una clase da verde. No se cambió: hay servicios que de verdad no
  tienen algunas, y la cobertura mínima lo frena.

## Desvíos del plan
Se sumó el commit que esperaba a #1069, con los controles que `antes_de_subir.sh` no corría.

## Riesgos residuales
- Dos ramas que tomen el mismo número de alarma no se ven entre sí: el rojo aparece al unirlas.
- `test_controles_en_rojo.py` prueba el último commit, no lo que está sin guardar.

## Decisiones y ambigüedades
- La lista de 88 pendientes de límites no se corrigió: es de cada servicio. Sólo se impidió que crezca.
- Los números de alarma se comparan por nombre: una constante `PRUEBA = "ALR-43"` exige que la alarma se llame «prueba…».

## Unión con el tramo 2B (`7f2521afc`)
- Con los tramos 1 y 2B entraron nueve campos sin máximo, que el control ahora ve: seis `version` de `publicidad` y tres `edicion` de `notificaciones`. Llevan el mismo máximo que los demás campos de versión (2147483647). El tope de pendientes no subió, y el de `garantia` baja de 5 a 3.
- El comparador también mira las extensiones y la identidad de réplica (P3 de R4): 35 casos.
- El paso de CI pasó a `6b9`, porque `6b7` ya lo usa `verificar_porcentajes.py`, que además se suma a `antes_de_subir.sh`.
- Repetido sobre la unión: 39 fallas puestas, 0 sin ver; `antes_de_subir.sh` en verde; dev `09133123a` se actualiza igual que una base nueva.
