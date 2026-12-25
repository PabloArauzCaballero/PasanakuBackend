# Plan — Antes de desplegar se sabe si falta alguna tarifa

- Fecha: 2026-12-25 · Repo: pasanakubackend · Predecesor: condición 146 (#1131), sobre la 98 (#1121) · Origen: P2 de R5 en #1121 (PRODUCCIÓN)
- Resultado observable: quien despliega corre un control que frena y nombra la operación sin tarifa, en vez de enterarse por ventas rechazadas.
- Kill-test: un ambiente con la versión 2 del tarifario sin COM_COMPRA y el control dice que está todo bien.

## Hallazgos
- Desde la condición 98 una operación sin tarifa se rechaza. La semilla agrega COM_COMPRA solo a la versión 1.
- El catálogo tiene un hecho activo que ningún servicio cotiza (CICLO_INICIADO): mirar «todos los activos» frenaría siempre.

## Diseño
1. Una consulta de solo lectura, con las otras de `despliegue/diagnosticos`, en el formato que pidió D1: una fila por operación que falta y al final `SEGUIR` o `PARAR`. No propone ningún precio.
   Mira también la versión en preaviso (P2 de R5 en #1134): si nace incompleta, frenaría las ventas el día que empiece a regir.
2. Mira solo las operaciones que se cotizan. Su lista la compara con el código `verificar_tarifas.py`, en CI.
3. No frena el arranque de `tarifas`: un catálogo incompleto dejaría sin cobrar todo lo demás.

## Alcance
- IN: la consulta y su control en CI. OUT: engancharla en el pase (D1), cargar la tarifa (una persona, como versión nueva).
- Ambigüedades: ninguna.

## H1 — El control previo
**CA:** Dado un ambiente sin una tarifa, cuando se corre el control, entonces frena y la nombra. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — La consulta y su lista
**CA:** ídem. **DoD:** ídem. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La consulta | Completa: SEGUIR. Vigente o en preaviso incompleta, dos que rigen o ninguna: PARAR, con lo que falta | `psql -f tarifario_vigente_incompleto.sql` en cinco casos | HECHO |
| H1.S1.M2 | La lista al día | Si falta o sobra una operación, CI falla | `verificar_tarifas.py --self-test` | HECHO |
