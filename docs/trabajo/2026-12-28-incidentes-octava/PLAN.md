# Plan — Aviso a los afectados por un incidente, unido a la octava

- Fecha: 2026-12-28 · Base: `claude/f1-ensayo-septima-20261227` · Predecesor: `../2026-12-25-e12s-aviso-a-afectados`
- Resultado observable: un incidente con datos personales no queda «notificado» si no se avisó; la lista la carga una persona y la confirma otra.
- Kill-test: marcarlo notificado sin ninguna persona avisada.

## Alcance
- IN: los commits `47ec380b93..7296e26ce8` de la rama vieja, adaptados. OUT: el resto de esa rama; las pruebas web que ya estaban en rojo.

## H1 — Traer y adaptar
**CA:** Dado el código actual, cuando se aplica el bloque, entonces compila, sus pruebas pasan y una base existente se actualiza.
**DoD:** Gradle de `cumplimiento`, `notificaciones` y contratos; backoffice; `esquema_sobre_base_existente.sh`; `verificar_*`.
**Estado:** HECHO

### H1.S1 — Unión
**CA:** sin choques ni reglas repetidas. **DoD:** `verificar_*`. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Aplicar la diferencia con fusión de tres vías | sin marcas de choque | `scripts/regenerar.sh` | HECHO |
| H1.S1.M2 | Renumerar la regla a R-SEG-32 | un solo R-SEG-21 | `verificar_boveda.py` | HECHO |
| H1.S1.M3 | Rutas nuevas por permiso (ADR-095) | ninguna ruta nueva pide un rol | `:plataforma:comun-pruebas:contractTest` | HECHO |
| H1.S1.M4 | Comprobar pruebas, pantalla y actualización de base | verde en lo propio | los del DoD de H1 | HECHO |
