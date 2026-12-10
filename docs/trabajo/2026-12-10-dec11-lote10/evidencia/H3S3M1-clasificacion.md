# H3.S3.M1 · campaña contra stack local con `kyc` y almacén (dec11-lote10)

Stack local descartable, datos sintéticos, esquema nuevo (sin `grupos.periodo.monto_recaudado`): Postgres 16 (5433), Kafka, MinIO (`bitnamilegacy/minio`, como en dec3), `identidad`, `kyc`, `aportes`, `cumplimiento`, `organizador`, `grupos`, `nucleo-financiero`, `auditoria`, `entregas`, proxy por prefijo como sustituto declarado de Kong (`proxy_local.py`).
Cuentas de servicio sintéticas: `kyc`→identidad (`cuenta_servicio_kyc.py`, dec3) y `grupos`→identidad (`cuenta_servicio_grupos.py`, copia con el rol `SERVICIO_GRUPOS`).

Hallazgo de la primera corrida (ENVIRONMENT, resuelto): sin credencial de servicio de `grupos`, `POST /grupos/{id}/invitaciones` respondió 500 `AP-INT-01` (falla cerrado, `PersonasPorHttp.usuarioDelTelefono`); y sin credencial de `kyc` la decisión CU-02 respondió 422 `AP-CU01-13`. Con las dos cuentas: invitación 201 y decisión 200. Observación a registrar (no se cambió, fuera de alcance): la falta de credencial de servicio sale como 500 genérico en `grupos`.

Resultado el ejecutor de la campaña (`campania_*.py`, sin modificar) (sin modificar), `BASE_API=http://127.0.0.1:8080/api/v1`: **0 respuestas 5xx** — 22×200, 2×201, 4×400, 4×401, 7×404, 7×410, 18×422 (`H3S3M1-campania-completa.txt`). Misma clasificación que dec7 (`docs/trabajo/2026-12-10-dec7-movil/evidencia/H1S2M1-clasificacion.md`), con una diferencia verificable: 3 pasos de postulación de organizador que antes daban 404 ahora dan 410 `AP-CU90-08` (organizador profesional retirado, D25) y la invitación CU-69 da 201. Clases: los 404/400/401 son guiones anteriores al contrato (TEST_BUG), los 410 son D28/D25 (esperados) y los 422 son negativos de contrato.

H7.S1.M3 (`h7_flujo_aprobada.py`, `h7s1m3-salida.txt`): alta con OTP → 6 fotos a MinIO → aprobación por OFICIAL_CUMPLIMIENTO 200 → `ACTIVO/BASICO` 0,1 s después por el evento `kyc.verificacion_resuelta` → login de dispositivo nuevo 200 y sesión usable (`GET /billetera/cuentas/propia` 200 `ACTIVA`) → credencial equivocada 422 `AP-CU04-01`.
H7.S2.M1 (`--dejar-pendiente`, `h7s2m1-salida.txt`): queda un expediente `EN_REVISION` en `kyc.verificacion_kyc` para la cola «Por decidir».

No cubierto: gateway Kong real; captura de pantallas del backoffice (las de dec3 siguen vigentes, no se rehicieron); los guiones `h2_*`/`h3_*` siguen sin reescribirse (H6.S8.M1, ya HECHO por dec7); MinIO de otra distribución.
