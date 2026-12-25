> **AVANCE: 5 / 5 — 100 %.**

# Reporte — Un oyente nuevo no pierde lo que ya se publicó (condición 124)

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e6-observabilidad-proveedores-20261225-h19`
- Peldaño alcanzado: `VERIFIED` (procesos reales con Kafka y PostgreSQL). Falta la CI completa.

**Qué pasaba:** seis servicios empezaban a escuchar «desde ahora». Lo publicado antes de que un oyente nuevo arrancara por primera vez se perdía sin dejar rastro.
**Qué cambia:** los seis leen desde el principio, y la CI frena a un servicio con oyentes que no lo haga.

**El otro lado:** revisé los 16 oyentes uno por uno; la tabla está en [OYENTES.md](./OYENTES.md). Dos necesitaban cuidado:
- **Cuota en mora (`garantia`):** un aviso viejo podía abrirle un expediente a quien ya había pagado. Ahora pregunta la deuda de hoy; si ya no debe, no hace nada. Si debe, el expediente lleva los días de mora de hoy, no los del aviso (lo encontró R3).
- **Chat en vivo (`conversaciones`):** sigue leyendo desde ahora, a propósito.

## Completado
| ID | Qué se logró | Verificación | Resultado |
|---|---|---|---|
| H1.S1.M1 | Una prueba por servicio: publicar dos veces, arrancar, procesar una | [rojo-sin-el-cambio.txt](./evidencia/rojo-sin-el-cambio.txt) | Rojo sin el cambio, PASS con él |
| H1.S1.M2 | Los seis leen desde el principio | la misma prueba, en cinco servicios | PASS |
| H1.S1.M3 | Mora: con la cuota pagada no abre; sin respuesta de `aportes`, reintenta; con un aviso de hace cinco días anota 6, no 1 | `CU25AvisoViejoTest` | PASS |
| H1.S1.M4 | Control de CI | [control-de-ci.txt](./evidencia/control-de-ci.txt) | Frena si falta |
| H1.S1.M5 | Tabla, suites y guardias | abajo | PASS |

## A medias
Ninguna.

## Pendiente
Ninguno.

## Evidencia
```text
auditoria 316 · conversaciones 274 · entregas 476 · garantia 454 · publicidad 524 · transparencia 349 · comun-pruebas 126 (con testBarrido) -> 0 fallas
guardias del repositorio -> todas en 0
```
- **Dinero (91.6):** no hay asientos nuevos. Los oyentes que mueven plata ya eran únicos por transacción o por fondo.
- **Debido proceso (91.4):** el expediente se abre por lo que se debe hoy, no por lo que decía el aviso.
- **Entre servicios (98.8):** `garantia` → `aportes` (consulta que ya existía, con su pacto). Si `aportes` no contesta, no se abre nada y se reintenta.

### Unión con dev `fe36bf9ca` (#1097)

Dev ya había puesto `earliest` en cinco de los seis servicios. Quedó un solo bloque `consumer` y una sola dependencia
`commons-codec` por servicio, los de dev; de esta rama queda el de `conversaciones`. Tareas de integración corridas con la unión:

```text
auditoria 122 casos 0 fallas · conversaciones 157 · entregas 278 · garantia 228 · publicidad 265 · transparencia 207 (0 fallas en todas)
comun-pruebas: test 70 · contractTest 24 · testBarrido 10 (0 fallas)
python3 scripts/test_listar_topicos.py -> OK
```

## No cubierto
- `conversaciones` no tiene prueba de arranque: su único oyente lee desde ahora a propósito. Lo cubre el control de CI.
- Los demás oyentes de cada servicio: la prueba ejercita uno por servicio, y la configuración es la misma para todos.
- Los oyentes nuevos que todavía no están en `dev`.

## Desvíos del plan
- En lugar de un corte por fecha, el oyente de mora confirma la deuda. Un corte dejaría sin expediente a quien entró en mora durante una caída larga.

## Riesgos residuales
- Si `aportes` está caído más de un minuto, el aviso de mora va a la cola muerta y hay que reprocesarlo. Ya pasaba lo mismo con `grupos`.
- Si algún día un grupo repite ciclo, el oyente del grupo perfecto tiene que comparar el ciclo antes de devolver el fondo.
- `auditoria` recibe el mismo cambio en #1092: al unir queda una sola vez.

## Decisiones y ambigüedades
| Tema | Supuesto | Quién confirma |
|---|---|---|
| Historia de Kafka | 7 días, el valor por omisión | Operaciones, si lo cambia |
