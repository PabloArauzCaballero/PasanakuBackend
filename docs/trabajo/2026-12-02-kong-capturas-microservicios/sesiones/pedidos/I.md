# Pedidos del lote I

## P-I-1 · `servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml` (lo cambia EJEC-10)

- **Qué necesito:** el contrato de la lectura nueva `GET /billetera/{cuentaId}/consumo-de-limites`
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

## P-I-5 · `scripts/generar_ddl.py` (lo cambian EJEC-7, EJEC-10 y EJEC-11): retirar una FK en entornos ya provistos

- **Qué pasa:** H4.S5.M3 cambió `anunciante.organizador_id` de FK cruzada a referencia lógica en el modelo
  (`docs/entidades/14_publicidad_campanas.puml`). El sql regenerado ya no crea `fk_anunciante_organizador_id`, pero en una
  base ya provista la FK **sigue** al re-aplicar (`evidencia/H4.S5.deriva.txt`): el generador emite
  `DROP CONSTRAINT IF EXISTS` solo para las FK que siguen en el modelo. No escribí DDL a mano (97.1.3).
- **Qué pido:** que `generar_ddl.py` emita `DROP CONSTRAINT IF EXISTS` para las FK retiradas (una lista de retiradas por
  módulo, o comparando contra el catálogo), y aplicarlo en TEST/PROD con su backup (97.3.6).

## P-I-6 · `docs/Restricciones.md` → `sql/40_reglas/restricciones.sql` (los cambian EJEC-7, EJEC-10 y EJEC-11)

- **Qué pasa:** el trigger `fn_pub_moderador_distinto` (R-PUB-05) hace `JOIN organizador` desde el esquema de publicidad
  (`Restricciones.md:3498`). Es la misma lectura cruzada, pero en la base. Además corre con los permisos de
  `svc_publicidad`, que no tiene `SELECT` sobre `organizador` (`sql/00_base/03_permisos.sql:67-71`): con el rol real, el
  trigger fallaría. Desde H4.S5.M3 la aplicación verifica R-PUB-05 preguntándole a `organizador` (falla cerrado).
- **Qué pido:** retirar el `JOIN organizador` del trigger (dejar la regla para socios comerciales, o retirar el trigger) en
  la fuente `docs/Restricciones.md`, cuando no choque con el MVP. No lo toqué.

## P-I-7 · `servicios/organizador/src/main/resources/openapi/organizador.yaml` y `cumplimiento.yaml` (los cambia EJEC-7)

- Mismo supuesto que P-I-1: hunks solo aditivos, merge comprobado con `git merge-file` contra EJEC-7 → 0 conflictos
  (`evidencia/H4.S5.M3-productor.txt`). organizador: ruta `consultarEstadoDeOrganizador` + esquema `EstadoDeOrganizador`.
  cumplimiento: una línea de cabecera que documenta `AP-CU40-04`. Pido confirmar y que el bump de versión lo haga quien
  integre después de EJEC-7.
- Rol `SERVICIO_PUBLICIDAD` y variables `PUBLICIDAD_SERVICIO_*` / `URL_ORGANIZADOR`: igual que P-I-2/P-I-3.

## P-I-3 (ampliado, BLOQUEA CI 6h) · `scripts/generar_compose.py`

`generar_compose.py --coolify` exige que toda `${VAR}` de un `application.yml` esté declarada en sus tablas, y falla
(exit 1) con las nueve variables nuevas. La clave ya no tiene valor por omisión (regla 90.3.4, gate
`SecretosSinDefaultBarridoTest`), igual que garantia. Agregar, junto a `GARANTIA_SERVICIO_*`:

- tabla local: `"CUMPLIMIENTO_SERVICIO_TELEFONO": ""`, `"CUMPLIMIENTO_SERVICIO_CLAVE": ""`,
  `"CUMPLIMIENTO_SERVICIO_TOTP_SEMILLA": ""` y lo mismo con `ERP_` y `PUBLICIDAD_`;
- tabla Coolify: `"<X>_SERVICIO_<Y>": "${<X>_SERVICIO_<Y>:-}"` para las mismas nueve;
- regenerar `docker-compose.coolify.yml` y `despliegue/coolify/`.

No lo edité: lo cambia EJEC-10 y el ejecutor no toca archivos compartidos (el intento quedó denegado).
