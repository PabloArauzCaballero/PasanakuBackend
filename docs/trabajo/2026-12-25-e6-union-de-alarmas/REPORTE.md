> **AVANCE: 12 / 12 — 100 %.**

# Reporte — La cadena de alarmas, en una sola unión sobre el tramo 2B

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h27`
- Peldaño de evidencia alcanzado: `TESTED` para la unión. El recorrido con procesos reales es el de #1141 y no se repitió acá.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | #979, #1026, #1042, #1092, #1094, #1123, #1141 y #1041 sobre el 2B | `revisar_humo.py` y humo | PASS, 176/176 |
| H1.S1.M2 | Las alarmas ALR-05 a 08 pasan a ser ALR-36 a 39; ALR-05 queda para el correo cerca del tope | `:plataforma:comun-pruebas:test` | PASS |
| H1.S1.M3 | Commit de formato del 2B sumado; un archivo del backoffice que la unión dejaba en 201 líneas volvió a 200 | `yarn lint` | PASS (sin los dos paquetes de Dart, ver «No cubierto») |
| H1.S1.M4 | nucleo-financiero 3.25.0 y generados al día | `bash scripts/regenerar.sh` | PASS |
| H1.S2.M1 | El esquema se aplica en una base nueva, dos veces, y sobre bases con datos de dev y de test | `scripts/ci/esquema_sobre_base_existente.sh` | PASS |
| H1.S2.M2 | El control diario de saldos funciona con el rol real del servicio | `:servicios:nucleo-financiero:integrationTest` | PASS, 1047 |
| H1.S2.M3 | Suites de los siete servicios tocados | ver evidencia | PASS |
| H1.S2.M4 | Backoffice: tipos, pruebas y lint | `yarn typecheck`, `test:front`, `lint` | PASS, 1945 |
| H1.S2.M5 | Evaluador; ALR-33 y ALR-34 siguen apagadas | `python3 -m unittest` | PASS, 53 |
| H1.S2.M6 | Contratos y barrido | `contractTest`, `testBarrido` | PASS |
| H1.S2.M7 | Queda escrito que ALR-12 no vigila hasta #1032 | [guía](../../operacion/alarmas/ALR-12-libro-contable-apagado.md) | PASS |
| H1.S2.M8 | Las 36 consultas de las alarmas andan entrando como `rol_alarmas` | `python3 despliegue/alertas/probar_con_el_rol.py` | PASS |

## A medias
Ninguna.

## Pendiente
Ninguna de este plan. Fuera de él: encender ALR-33 y ALR-34 (R1 revisa el cálculo) y las alarmas 45, 46, 49, 51, 52 y 53.

## Evidencia
[corridas.txt](./evidencia/corridas.txt). Artifact de capturas: ninguno, la unión no suma cambios visuales a los de sus PR.

**Lo que la unión encontró.** El control diario de saldos contables (ALR-27) llamaba a su función sin decir en qué esquema vive. La prueba pasaba porque veía todos los
esquemas; el 2B hizo que cada prueba vea solo los de su rol, y ahí falló. Desplegado habría fallado todos los días. Se corrigió nombrando el esquema, y no hay
otra llamada igual en el código de los servicios.

**Lo que encontró R3 (P1).** ALR-05 llegó del 2B leyendo una tabla que `rol_alarmas` no puede leer. Desplegado, esa regla no vigilaba nunca y además ninguna vuelta
terminaba completa: el contenedor quedaba «no sano» y ALR-44 sonaba en falso. Nuestras pruebas entraban como el dueño de la base. Ahora ALR-05 lee una función que solo
cuenta correos, y una prueba nueva entra con el rol real, corre todas las consultas y las compara con las del dueño. Corre en el CI.
[Antes y después](./evidencia/consultas-con-el-rol-real.txt).

**Seguridad (90.6), dinero (91.6) y entre servicios (98.8).** Los controles y sus pruebas son los de cada PR y corrieron de nuevo dentro de las suites de arriba.
Lo único nuevo en código de producción es el nombre del esquema: ni mueve plata ni cambia permisos.

## No cubierto
- El formato de los dos paquetes de Dart: acá no hay Dart instalado. La unión no toca ningún archivo Dart escrito a mano.
- La unión en el CI: sube con `[skip ci]` hasta que F1 dé turno.
- El recorrido con contenedores reales sobre esta punta.

## Desvíos del plan
- R4 encontró dos controles del CI en rojo que las guardias locales no corrían: el evento sin oyente, declarado con dueña E13, y el vigía del host, que no miraba los
  contenedores `alarmas` y `grafana`. Corregidos. Ahora se corren todos los pasos de «La boveda y el esquema no divergen» antes de entregar.
- El plan se escribió con la unión ya hecha: hasta entonces regía el de cada rama.

## Riesgos residuales
- **ALR-12 no suena en TEST.** La medida que mira la publica #1032, que entra en PRODUCCIÓN. Mientras tanto, una entrega sin asiento la avisa ALR-11.
- El vigía del silencio de las alarmas (ALR-44) cuenta desde que arrancó `notificaciones`. Si ese servicio se reinicia cada menos de 10 minutos, no llega a avisar
  por la campana. Un servicio que reinicia en bucle lo avisa el vigía del host.
- `notificaciones.alarmas_sin_revisar` no tiene oyente en esta rama: el correo es de E13 y entra con la corrida de E12. La campana ya avisa.
- Con ALR-33 y ALR-34 apagadas, nadie avisa solo si falta plata en custodia. La brecha contra el extracto (ALR-01) sí avisa.

## Decisiones y ambigüedades
- Una restitución que no se pudo hacer queda a la vista como pendiente. Cómo se cierra lo decide el usuario.
