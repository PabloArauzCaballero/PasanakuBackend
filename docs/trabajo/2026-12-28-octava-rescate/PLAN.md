# Plan — Octava: traer código ya escrito que nunca se unió

- Fecha: 2026-12-28 · Rama: `claude/f1-cierre-recorridos-20261227` · Predecesor: cierre de recorridos
- Resultado observable: cada bloque queda unido, adaptado y con sus pruebas en verde, con un SHA propio.
- Kill-test: una prueba del bloque sigue verde al quitar el cambio que dice probar, o no corre.

## Alcance
- IN: los commits de cada bloque, adaptados. OUT: `e46ca84f7b`, `bd42aab4ba`, retirar CU-21, «anular factura».
- Ambigüedades: ninguna.

## H1 — Bloques unidos
**CA:** dada la rama, cuando se corren las suites de los módulos tocados, entonces pasan. **DoD:** salida en `evidencia/`. **Estado:** A MEDIAS

### H1.S1 — Un bloque por fila
**CA:** ídem. **DoD:** ídem. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Cuotas (condición 182) | suites de `garantia` y `aportes` pasan | `gradlew` de ambos | HECHO · garantia y aportes en verde; dos pruebas caen sin el arreglo |
| H1.S1.M2 | Plazos de defensa en hora de La Paz | pasan | `identidad` | DESCARTADO · lo trae la sesión de ramas (471f188047 y 83fb8073d2, posteriores), a la que le asignaron CU-134 |
| H1.S1.M3 | Cuando un servicio no contesta | pasan | `grupos`, `entregas` | A MEDIAS · 65c846dcda aplicado, grupos en verde; faltan cb34e7f5a3 y 2dc2e23293 |
| H1.S1.M4 | Avisos y app | pasan | `entregas`, `notificaciones`, `flutter test` | TODO |
| H1.S1.M5 | Chicos | pasan | los de cada uno | TODO |
