# Plan — Sacar un correo real de los datos de desarrollo (E12 · 3)

- Fecha: 2026-12-25 · Rama: `claude/e12-autenticador-20261225-h4` · Autorizado por el usuario el 2026-12-25
- Resultado observable: la cuenta de desarrollo `USR000091` usa un correo inventado de un dominio reservado.
- Kill-test: buscar en el repositorio el usuario de ese correo devuelve algún archivo.

## Alcance
- IN: el seeder, su README, el SQL generado y un plan viejo que lo repetía. OUT: el historial de git, que no se reescribe.

## H1 — Correo reemplazado
**CA:** Dado el repositorio, cuando se busca la dirección, entonces no aparece. **DoD:** búsqueda vacía y semilla dos veces. **Estado:** HECHO
### H1.S1 — Datos
**CA:** la semilla es idempotente. **DoD:** conteos iguales. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Reemplazar en el seeder y regenerar el SQL | sin edición a mano del SQL | `generar_semillas.py` | HECHO |
| H1.S1.M2 | Reemplazar en el resto de los archivos | 0 archivos | `git grep` | HECHO |
| H1.S1.M3 | Correr la semilla dos veces | mismos conteos | `sembrar_dev.sql` | HECHO |
