-- Una tercera cuenta SINTETICA de participante (C). Un grupo exige al menos 3 integrantes: con A y B (17) no se puede iniciar ninguno, y el flujo principal (crear, unirse, iniciar, aportar) no se podia probar por la API en TEST.
-- GENERADO desde infra/seeders/dev/29-tercer-participante-e2e.json — no editar a mano.

-- SINTETICO · apto_produccion=false. Una persona inventada, tercer integrante de los grupos de prueba.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO usuario (id, codigo_publico, nombres, apellidos, telefono_e164, correo, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES
      ('e2e00000-0000-4000-8000-0000000000e1', 'SINT-E2E-C', 'Cuenta C', 'Sintetica E2E (tercer integrante)', '+59170009107', 'sint-e2e-c@example.invalid', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now())
    ON CONFLICT (codigo_publico) DO NOTHING;
  END IF;
END $siembra$;

-- PARTICIPANTE, igual que B (17). Lo firma el otorgante sintetico SINT-E2E-0.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO asignacion_rol (id, usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en, vigente_hasta) VALUES
      ('e2e00000-0000-4000-8000-0000000000e2', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-C'), (SELECT id FROM rol WHERE codigo = 'PARTICIPANTE'), 'GLOBAL', NULL, (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-0'), now() - interval '1 hour', NULL)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SMS MARCADOR, igual que B (17): no autentica nada. El TOTP real lo siembra arrancar_totp_test.sh.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO factor_mfa (id, usuario_id, tipo, secreto_cifrado, activo, es_principal, confirmado_en, version_llave) VALUES
      ('e2e00000-0000-4000-8000-0000000000e3', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-C'), 'SMS', 'enc:v1:sintetico-e2e-sms-c', TRUE, TRUE, now() - interval '1 hour', 1)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- Billetera BOB en cero, con los valores de AperturaDeBilleteras: a una cuenta sembrada nadie le emite identidad.usuario_registrado.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO cuenta_billetera (id, numero_cuenta, tipo, usuario_id, moneda, estado, nivel_debida_diligencia, permite_saldo_negativo, fecha_apertura, politica_billetera_id) VALUES
      ('e2e00000-0000-4000-8000-0000000b0003', 'BOB-8000000000000003', 'USUARIO', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-E2E-C'), 'BOB', 'ACTIVA', 'SIMPLIFICADA', FALSE, now(), (SELECT id FROM politica_billetera WHERE codigo = 'GENERAL_BOB'))
    ON CONFLICT (numero_cuenta) DO NOTHING;
  END IF;
END $siembra$;
