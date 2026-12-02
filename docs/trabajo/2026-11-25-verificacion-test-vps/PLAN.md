# Plan — Pedido al agente con acceso al VPS (TEST): promoción #531

- Fecha: 2026-11-25 · Repos: ninguno se modifica (operación en el VPS) · Predecesor: PR #531
- Origen: PEDIDO-AGENTE-VPS.md (Descargas de Pablo)
- Resultado observable: TEST desplegado con #531, tema de revocaciones creado y salud comprobada.
- Kill-test: readiness `revocacion` de identidad distinta de UP.

## Alcance
- IN: pasos 0 a 4 del pedido.
- OUT: paso 5, rama main, reinicios de PostgreSQL/PgBouncer/MinIO/Redis/Kafka, DDL o datos a mano.
- Ambigüedad: el pedido pide el tema ANTES de que test avance, pero #531 ya está mergeado; se hace cuanto antes.

## H1 — TEST verificado tras #531
**CA:** dado #531 mergeado, cuando se despliega, entonces identidad queda con `revocacion` UP y los dominios responden.
**DoD:** salida literal de cada paso en evidencia/.  **Estado:** A MEDIAS

### H1.S1 — Pasos del pedido
**CA:** cada paso con PASS/FAIL/BLOQUEADO.  **DoD:** evidencia por paso.  **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M0 | Foto inicial (solo lectura) | salidas capturadas | systemctl, tail del log, docker ps, df, free | HECHO |
| H1.S1.M1 | Tema de revocaciones | cleanup.policy=compact,delete | kafka-topics --describe | HECHO |
| H1.S1.M2 | Seguir el autodespliegue | log con inicio, fin y commit | tail del log, git rev-parse | HECHO |
| H1.S1.M3 | Esquema y semillas (solo lectura) | tablas y conteos; marca dev ausente | psql de solo lectura | HECHO |
| H1.S1.M4 | Salud (solo lectura) | servicios arriba, revocacion UP, 4 dominios | docker ps, readiness, curl | A MEDIAS |
| H1.S1.M5 | Respaldo de la base antes de aplicar | archivo creado | pg_dump -Fc | HECHO |
| H1.S1.M6 | Secretos vacíos definidos (autorizado: Pablo) | largo 64 | definir-secretos-test.sh | HECHO |
| H1.S1.M7 | Arreglar la expansión del esquema | aplica y es idempotente | ensayo local y PR #535/#536 | HECHO |
| H1.S1.M8 | Recuperar disco (autorizado: Pablo) | disco con margen | df antes y después | HECHO |
| H1.S1.M9 | Recrear el job esquema borrado por la limpieza | el autodespliegue aplica el esquema | log: listo en f0cb297 | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Despliegue en curso antes de crear el tema | 401 con sesion_id | crear el tema primero y comprobar readiness |
| Carga/OOM al reconstruir | afecta otro proyecto | vigilar uptime y free, no lanzar builds |
