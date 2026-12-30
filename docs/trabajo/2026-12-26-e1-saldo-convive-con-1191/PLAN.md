# Plan — El saldo rápido: el arreglo de Pablo (#1191) y la pregunta única (228), juntos

- Fecha: 2026-12-26 · `nucleo-financiero` · Predecesor: la última unión (E13) y `bb206ad7e` · Origen: choque entre #1191, ya en `dev`, y #1192
- Resultado observable: ver el saldo tarda lo mismo con un grupo que con cincuenta, también si hay que volver a un `aportes` anterior.
- Kill-test: con `aportes` colgado, diez personas a la vez, alguna espera más de cinco segundos.

## Diseño
1. Primero la pregunta única. Si `aportes` contesta **404**, no la conoce: es anterior, y se usa el camino de Pablo, grupo por grupo y de a ocho.
2. Solo el 404. Ante un 5xx, un corte o una espera vencida, no se sabe: se muestra el disponible y se omite lo comprometido. Nunca cero ni una suma incompleta.
3. Al respaldo se le agrega lo que R4 y R7 midieron que faltaba: tres segundos para todo, hasta cien consultas en fila entre todas las personas, y al primer grupo que falla se retiran de la fila los que faltan.
4. `grupos` lista hasta cincuenta y no avisa si cortó. Con cincuenta justos, el respaldo contesta que no se sabe.
5. `PrecalentamientoDelAlta`, de #1191, entra sin cambios. En la fixtura del tipo de cambio queda el día de La Paz, que ya usaba la unión.

## Alcance
- IN: el choque. OUT: el contrato, que no cambia.
- Ambigüedades: ninguna.

## H1 — Los dos arreglos conviven
**CA:** Dada una persona con muchos grupos, cuando mira su saldo, entonces lo ve rápido y con el importe correcto, o sin lo comprometido si no se sabe. **DoD:** los de abajo. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — La unión
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El orden | Solo el 404 lleva al respaldo; la misma suma por los dos caminos | `*HechosPorHttp*`, `*HechosEnParalelo*`, `*EstadoGrupoPorGrupo*` | HECHO |
| H1.S1.M2 | El respaldo no se cuelga | Diez personas con `aportes` colgado: nadie espera más que el plazo, y después no queda fila | `*EstadoGrupoPorGrupo*` | HECHO |
| H1.S1.M3 | Medidas | Las tres variantes con 1, 16 y 50 grupos, y con `grupos` lento y caído | ensayo con los tres servicios | HECHO |
| H1.S1.M4 | Regresión | 0 fallas | `nucleo-financiero`, `testBarrido` | HECHO (2026-12-30, plata-hecha): `nucleo-financiero` completo y `testBarrido`: 0 fallas. `build.gradle.kts:41`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
