# Pedidos del lote I

## P-I-1 · `servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml` (lo cambia EJEC-10)

- **Qué necesito:** el contrato de la lectura nueva `GET /consumos-de-limite/cuentas/{cuentaId}`
  (`consultarConsumoDeLimites`) y sus esquemas `ConsumoDeLimites` / `ConsumoDeLimite` (H4.S5.M2).
- **Qué hice, y por qué no esperé:** el lote me asigna "el contrato OpenAPI de esa lectura" en `nucleo-financiero`, pero la
  regla de arranque dice pedir todo archivo que cambie una rama `origin/claude/mvp-*`, y EJEC-10 cambia esta yaml.
  Ambigüedad registrada; supuesto tomado: **agregué un hunk solo-aditivo** (una ruta antes del comentario de CU-51 y dos
  esquemas antes de `responses:`), sin tocar `info.version` ni nada que EJEC-10 edite, y comprobé el merge:
  `git merge-file` contra `origin/claude/mvp-ejec10-entregas-stepup` → **0 conflictos**
  (`evidencia/H4.S5.M2-productor.txt`). Sin el contrato el controlador no compila (la interfaz es generada).
- **Qué pido al orquestador:** confirmar el supuesto o indicar otra forma; y que el **bump de `info.version`** (aditiva,
  menor) lo haga quien integre después de EJEC-10, para no chocar con su cambio de versión.

## P-I-2 · `sql/60_semillas/10-roles-y-permisos.sql` y `seeders/minimos/10-roles-y-permisos.json` (los cambia EJEC-11)

- **Qué necesito:** el rol de servicio `SERVICIO_CUMPLIMIENTO` (GLOBAL, área SISTEMAS), igual que `SERVICIO_GARANTIA`
  (línea 16), y su cuenta de servicio en identidad. Sin él, la credencial de `cumplimiento` no se puede emitir en un
  entorno real y CU-40 de `cumplimiento` **falla cerrado** (deniega). No lo toqué.

## P-I-3 · `scripts/generar_compose.py` (lo cambia EJEC-10)

- **Qué necesito:** las variables vacías `CUMPLIMIENTO_SERVICIO_TELEFONO`, `CUMPLIMIENTO_SERVICIO_CLAVE`,
  `CUMPLIMIENTO_SERVICIO_TOTP_SEMILLA` y `URL_NUCLEO_FINANCIERO` para `cumplimiento` (mismo patrón que
  `GARANTIA_SERVICIO_*`, líneas ~97-112). No lo toqué; `application.yml` de `cumplimiento` ya las lee con default vacío.

## P-I-4 · Rol `SERVICIO_ERP` (mismos archivos que P-I-2 y P-I-3)

- Igual que P-I-2/P-I-3 pero para `erp` → `nucleo-financiero` (H4.S5.M1): rol `SERVICIO_ERP` en semillas y variables
  `ERP_SERVICIO_TELEFONO`, `ERP_SERVICIO_CLAVE`, `ERP_SERVICIO_TOTP_SEMILLA`, `URL_NUCLEO_FINANCIERO` para `erp` en el
  compose. Sin ellas, CU-100 no cierra y CU-106 no genera (falla cerrado, AP-CU100-06 / AP-CU106-05).
