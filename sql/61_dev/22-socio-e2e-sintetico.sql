-- Una cuenta SINTETICA de socio comercial para el E2E del portal del socio (apps/portal-socios) contra el backend real de TEST: un usuario vinculado como ADMIN al socio demo «Aliado de demostracion 1» (21), con el rol ANUNCIANTE que da el permiso PORTAL_SOCIO.
-- GENERADO desde infra/seeders/dev/22-socio-e2e-sintetico.json — no editar a mano.

-- SINTETICO · apto_produccion=false. Una persona inventada que representa al socio demo en el portal.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO usuario (id, codigo_publico, nombres, apellidos, telefono_e164, correo, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES
      ('e2e00000-0000-4000-8000-0000000000d1', 'SINT-E2E-SOC', 'Socio', 'Sintetico E2E (portal)', '+59170009104', 'sint-e2e-soc@example.invalid', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now())
    ON CONFLICT (codigo_publico) DO NOTHING;
  END IF;
END $siembra$;

-- ANUNCIANTE GLOBAL: trae el permiso PORTAL_SOCIO (entrar al portal). Lo firma el otorgante sintetico de 17 (nadie se asigna un rol a si mismo).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO asignacion_rol (id, usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en, vigente_hasta) VALUES
      ('e2e00000-0000-4000-8000-0000000000d2', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-SOC'), (SELECT id FROM rol WHERE codigo = 'ANUNCIANTE'), 'GLOBAL', NULL, (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-0'), now() - interval '1 hour', NULL)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- MARCADOR de TOTP (no autentica nada): R-SEG-10 le exige TOTP a un rol operativo y scripts/verificar_seguridad.py exige que el seed de dev lo declare. El secreto es un literal de demostracion. sembrar_socio_test.sh lo DESACTIVA en TEST para que arrancar_totp_test.sh siembre el TOTP real (si no, lo saltaria como «ya tiene TOTP»).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO factor_mfa (id, usuario_id, tipo, secreto_cifrado, activo, es_principal, confirmado_en, version_llave) VALUES
      ('e2e00000-0000-4000-8000-0000000000d3', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-SOC'), 'TOTP', 'enc:v1:demo-totp-socio-e2e', TRUE, TRUE, now() - interval '1 hour', 1)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · vinculo ADMIN con el socio demo «Aliado de demostracion 1» (21). Es el control a nivel de objeto de publicidad y nucleo-financiero: sin esta fila el portal responde 404.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO representante_socio_comercial (id, socio_comercial_id, usuario_id, estado, rol, registrado_por, creado_en) VALUES
      ('e2e00000-0000-4000-8000-0000000000d4', 'c47a0000-0000-4000-8000-0000000000a1', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-SOC'), 'ACTIVO', 'ADMIN', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-0'), now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;
