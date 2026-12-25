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

## Ampliación (2026-12-25, autorizada por el usuario a las 04:08 UTC)
Reemplazar también el correo de `USR000090` y el nombre de las dos cuentas, que es el de una persona real. Se conservan los
códigos y la clave. OUT: el historial de git, y los documentos donde ese nombre figura como autor de una decisión.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M4 | Correo, nombre y fecha de nacimiento inventados en el seeder, el SQL y el README | ningún archivo conserva el correo | `git grep` → 0 | HECHO |
| H1.S1.M5 | El mismo nombre fuera de las pruebas de kyc, entregas y comun-web | ninguna prueba lo usa | `git grep` en `servicios` y `plataforma` → 0; pruebas en verde | HECHO |
| H1.S1.M6 | Semilla dos veces | mismos conteos | `sembrar_dev.sql` × 2 | HECHO |
