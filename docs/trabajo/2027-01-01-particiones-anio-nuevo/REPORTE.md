# Reporte — El esquema no se puede aplicar desde el 1 de enero de 2027

> **AVANCE: 2 / 3 — 66,7 %.**

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-particiones-anio-nuevo-20270101`
- Peldaño: `TESTED`.

## Causa
En TEST, `bitacora_evento` y `registro_acceso_datos` tienen sus meses cortados a la medianoche de La Paz. El SQL actual corta en UTC. Mientras los
meses ya existían, `IF NOT EXISTS` los salteaba. Desde el 1 de enero el bloque pide los 24 meses de 2027 y 2028, y el primero de
2028 empieza cuatro horas antes de que termine diciembre de 2027: `partition "..._202801" would overlap partition "..._202712"`.
El esquema corre en una transacción: frena y la base queda como estaba, pero ningún despliegue termina.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | El mes nuevo empieza donde termina el anterior, sea cual sea su corte | `bash scripts/ci/test_particiones_de_anio_nuevo.sh` | 24 `bien`, `TODO BIEN` — [prueba.txt](evidencia/prueba.txt) |
| H1.S1.M2 | La misma prueba sobre el SQL anterior | el mismo | 12 `MAL` — [sin-el-cambio.txt](evidencia/sin-el-cambio.txt) |

## A medias
### H1.S1.M3 — El esquema aplicado en TEST
- Qué anda: la prueba contra PostgreSQL 16.
- Qué no anda: en TEST el esquema frena con el código instalado.
- Qué falta exactamente: instalar este cambio y ver el contenedor `esquema` terminar en 0.
- Dónde quedó: esta rama.

## Pendiente
ninguna

## Evidencia
[prueba.txt](evidencia/prueba.txt), [sin-el-cambio.txt](evidencia/sin-el-cambio.txt).

## No cubierto
- La prueba usa una tabla con solo la columna de fecha: no ejercita índices ni claves.
- Un mes nuevo con filas ya guardadas en el desborde seguiría sin poder crearse; en TEST el desborde de la bitácora está vacío.

## Desvíos del plan
ninguno

## Riesgos residuales
- En una base vieja, enero de 2028 dura cuatro horas menos; de ahí en más los cortes son los de una base nueva.

## Decisiones y ambigüedades
- No se mueven los cortes viejos: son tablas de solo agregar.
