# Plan — Antes de desplegar se sabe si falta alguna tarifa

- Fecha: 2026-12-25 · Repo: pasanakubackend · Predecesor: condición 146 (#1131), sobre la 98 (#1121) · Origen: P2 de R5 en #1121 (PRODUCCIÓN)
- Resultado observable: quien despliega corre un control que frena y nombra la operación sin tarifa, en vez de enterarse por ventas rechazadas.
- Kill-test: un ambiente con la versión 2 del tarifario sin COM_COMPRA y el control dice que está todo bien.

## Hallazgos
- Desde la condición 98 una operación sin tarifa se rechaza. La semilla agrega COM_COMPRA solo a la versión 1.
- El catálogo tiene un hecho activo que ningún servicio cotiza (CICLO_INICIADO): mirar «todos los activos» frenaría siempre.

## Diseño
1. Una consulta de solo lectura, con las otras de `despliegue/diagnosticos`. Termina en 3 si falta algo. No propone ningún precio.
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
| H1.S1.M1 | La consulta | Completa: 0. Versión 1 o 2 sin COM_COMPRA, o sin tarifario: 3 y el nombre | `psql -f tarifario_sin_operaciones.sql` en cuatro bases | HECHO |
| H1.S1.M2 | La lista al día | Si falta o sobra una operación, CI falla | `verificar_tarifas.py --self-test` | HECHO |
