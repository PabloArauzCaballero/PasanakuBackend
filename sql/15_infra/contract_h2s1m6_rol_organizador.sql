-- H2.S1.M6 · CONTRACT: retira el rol ORGANIZADOR (D25: el creador del grupo con KYC lo administra; lo hace PARTICIPANTE).
-- Generado por scripts/generar_ddl.py — no editar a mano (RETIRO_H2S1M6_ROL en scripts/modelo.py).
-- DESTRUCTIVO sobre permisos: solo con `psql -v contraer_h2s1m6=1 -f sql/aplicar.sql`, o sea con el respaldo hecho y restaurado (97.3.6).
-- El rol no se borra (GU-16, FK RESTRICT): se fija identidad.rol.retirado_en y se revocan, con motivo, las asignaciones vigentes.
-- Aborta todo aplicar.sql sin cambiar nada si algun usuario con ORGANIZADOR vigente NO tiene PARTICIPANTE vigente (perderia el acceso),
-- o si no obtiene el lock en 20s. Idempotente: sin asignaciones vigentes ni rol activo no hace nada.
-- REVERSA: UPDATE identidad.rol SET retirado_en = NULL y reponer las asignaciones desde el pg_dump previo.

\if :{?contraer_h2s1m6}
DO $h2s1m6c$
DECLARE
  n BIGINT;
  rls_previo TEXT := current_setting('row_security');
BEGIN
  PERFORM set_config('row_security', 'off', true);
  PERFORM set_config('lock_timeout', '20s', true);
  IF to_regclass('identidad.rol') IS NULL OR to_regclass('identidad.asignacion_rol') IS NULL THEN
    RETURN;
  END IF;
  BEGIN
    LOCK TABLE identidad.asignacion_rol IN EXCLUSIVE MODE;
    LOCK TABLE identidad.rol IN EXCLUSIVE MODE;
  EXCEPTION WHEN lock_not_available THEN
    RAISE EXCEPTION 'H2.S1.M6 contract: sin lock sobre identidad.asignacion_rol/rol en %; no se cambia nada', current_setting('lock_timeout');
  END;
  SELECT count(DISTINCT ar.usuario_id) INTO n
    FROM identidad.asignacion_rol ar JOIN identidad.rol r ON r.id = ar.rol_id
   WHERE r.codigo = 'ORGANIZADOR' AND ar.revocada_en IS NULL AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now())
     AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol p JOIN identidad.rol rp ON rp.id = p.rol_id
                      WHERE p.usuario_id = ar.usuario_id AND rp.codigo = 'PARTICIPANTE'
                        AND p.revocada_en IS NULL AND (p.vigente_hasta IS NULL OR p.vigente_hasta > now()));
  IF n > 0 THEN
    RAISE EXCEPTION 'H2.S1.M6 contract: % usuarios con ORGANIZADOR vigente no tienen PARTICIPANTE vigente; no se cambia nada (la decision es de Pablo, con respaldo)', n;
  END IF;
  UPDATE identidad.asignacion_rol ar
     SET revocada_en = now(), motivo_revocacion = 'ROL_ORGANIZADOR_RETIRADO_D25'
    FROM identidad.rol r
   WHERE r.id = ar.rol_id AND r.codigo = 'ORGANIZADOR' AND ar.revocada_en IS NULL AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now());
  GET DIAGNOSTICS n = ROW_COUNT;
  RAISE NOTICE 'H2.S1.M6 contract: % asignaciones de ORGANIZADOR revocadas', n;
  UPDATE identidad.rol SET retirado_en = now() WHERE codigo = 'ORGANIZADOR' AND retirado_en IS NULL;
  GET DIAGNOSTICS n = ROW_COUNT;
  RAISE NOTICE 'H2.S1.M6 contract: % roles ORGANIZADOR retirados', n;
  PERFORM set_config('row_security', rls_previo, true);
END $h2s1m6c$;
\endif
