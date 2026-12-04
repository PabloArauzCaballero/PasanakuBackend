# Entrega B-m8m9 — error del borde con el contrato de la casa y comillas en compose

- Ejecutor: EJEC-B13 (nube) · Rama: `claude/kong-b-error-borde` (desde `origin/claude/kong-b-segunda-defensa`, PR #602)
- PR: draft con base `claude/kong-b-segunda-defensa`

| ID | Microtarea | Estado | Comando del DoD | Evidencia | Peldaño |
|---|---|---|---|---|---|
| H3.S2.M8 | Error del borde (502/503/504) con el contrato `{codigo, mensaje, trazaId}` | HECHO | `bash evidencia/H3.S2.M8-guiones/banco.sh aportaya/kong:m8` → `BANCO OK` (14 PASS); `construir_produccion.sh m8` exit 0 (85 PASS, 0 FALLA); `generar_gateway.py --verificar` exit 0; `test_generar_gateway.py` 30 OK | `evidencia/H3.S2.M8.txt` | VERIFIED (Kong 3.9.1 real + eco; sin TEST/VPS) |
| H3.S2.M9 | Comillas en los valores de entorno de `generar_compose.py` (P-F6-1) | TODO | — | `evidencia/H3.S2.M9.txt` | UNKNOWN |

## H3.S2.M8 — qué quedó

- **Códigos** (ADR-060 §13 y `.claude/skills/errores-api`): 502 `AP-BOR-01`, 503 `AP-BOR-02`, 504 `AP-BOR-03`, cuerpo
  `{codigo, mensaje, trazaId}`; `trazaId` = `X-Request-Id` de la respuesta.
- **Mecanismo**: `post-function` global generado (`ERRORES_DEL_BORDE`, `ERROR_DEL_BORDE_ENCABEZADO`/`_CUERPO` en
  `scripts/generar_gateway.py`), solo si `kong.response.get_source() ~= "service"`. `error_template_json` descartado
  (una plantilla para todo error de Kong, con el request ID de Kong): fuente en la evidencia §0.
- **Guardia de #602**: `inyectar.lua` admite ese `post-function` solo global, solo `header_filter`/`body_filter` y con
  la huella md5 del generador; 5 variantes nuevas `m8-*` en `probar_guardia.sh` → exit 4. Completa en verde.
- **Kill-test**: el mismo banco con la config de la base da 7 FALLA (cuerpos de Kong, HTML con `Accept: text/html`).
- **Archivos**: `scripts/generar_gateway.py`, `scripts/test_generar_gateway.py`, `despliegue/kong/{inyectar.lua,
  probar_guardia.sh,kong.yml,kong.test.yml,kong.desplegado.yml}`, ADR-060, `.claude/skills/errores-api/SKILL.md`,
  `evidencia/H3.S2.M8*`.
