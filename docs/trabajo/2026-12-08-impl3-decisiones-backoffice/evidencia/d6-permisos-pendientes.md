# D6 — 20 roles internos de Atlas: estado del reparto de permisos

Fuente de los roles y del reparto: `docs/trabajo/2026-10-18-backoffice-como-atlas/evidencia/atlas-roles-y-permisos.md`
(AtlasBackend `internal-rbac.roles.ts`, leído 2026-10-18). Decisión: D6 de `DECISIONES.md` (2026-12-08).

**Qué se sembró:** los 8 roles de Atlas que no existían (marcados «NUEVO»). Los otros 12 ya estaban sembrados, con su reparto
en permisos de Pasanaku. Los 8 nuevos quedan **sin permisos** (denegar por omisión): no otorgan nada hasta que se defina el reparto.

**Qué falta definir (y por qué no se hizo):** Atlas reparte 69 permisos con códigos propios (`workflows.read`, `reporting.read`…).
El catálogo de Pasanaku tiene otros códigos (`AUDITORIA_LEER`, `DATOS_SENSIBLES_LEER`…). No existe en el repo una tabla de equivalencia
Atlas → Pasanaku; inventarla violaría la regla 97.5.2. Hay que confirmarla con Pablo / Seguridad. Superposición declarada con roles propios:
`COMPLIANCE_MANAGER`≈`OFICIAL_CUMPLIMIENTO`, `COMPLIANCE_ANALYST`≈`ANALISTA_CUMPLIMIENTO`, `RISK_MANAGER`≈`RESPONSABLE_RIESGOS`,
`FINANCE_MANAGER`≈`TESORERIA`, `AUDITOR_READONLY`≈`AUDITOR_INTERNO`, `SUPPORT_AGENT`≈`SOPORTE`, `SUPER_ADMIN`≈`ADMIN_PLATAFORMA`.

| Rol Atlas | Estado | Permisos de Pasanaku hoy | Permisos de Atlas por mapear |
|---|---|---|---|
| `SUPER_ADMIN` | NUEVO | 0 | sin lista en la referencia (la descripción de Atlas dice acceso total solo para SUPER_ADMIN) |
| `SYSTEMS_ADMIN` | ya existía | 4 | sin lista en la referencia (la descripción de Atlas dice acceso total solo para SUPER_ADMIN) |
| `INTERNAL_IDENTITY_ADMIN` | ya existía | 7 | 8 |
| `OPERATIONS_MANAGER` | ya existía | 12 | 17 |
| `OPERATIONS_ANALYST` | ya existía | 5 | 7 |
| `RISK_MANAGER` | NUEVO | 0 | 9 |
| `RISK_ANALYST` | ya existía | 3 | 6 |
| `FRAUD_ANALYST` | ya existía | 7 | 8 |
| `COMPLIANCE_MANAGER` | NUEVO | 0 | 12 |
| `COMPLIANCE_ANALYST` | NUEVO | 0 | 7 |
| `COLLECTIONS_MANAGER` | ya existía | 3 | 6 |
| `COLLECTIONS_AGENT` | ya existía | 2 | 4 |
| `FINANCE_MANAGER` | NUEVO | 0 | 5 |
| `MERCHANT_OPERATIONS` | NUEVO | 0 | 7 |
| `DATA_GOVERNANCE_MANAGER` | ya existía | 2 | 13 |
| `DATA_QUALITY_ANALYST` | ya existía | 1 | 7 |
| `QA_ENGINEER` | ya existía | 1 | 9 |
| `AUDITOR_READONLY` | NUEVO | 0 | 1 |
| `SUPPORT_AGENT` | NUEVO | 0 | 3 |
| `EXECUTIVE_READONLY` | ya existía | 4 | 5 |
