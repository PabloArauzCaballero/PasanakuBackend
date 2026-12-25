-- Socio comercial de DEMOSTRACIÓN para el portal de socios (MKT Ola 2, lote L1): un socio ACTIVO con su expediente KYB APROBADO (cuatro ojos), tres documentos, sus usuarios ADMIN, VENTAS y ATENCION y dos productos (uno PUBLICADA con pieza APROBADA y uno BORRADOR con pieza PENDIENTE). Todo es SINTÉTICO.
-- GENERADO desde infra/seeders/dev/28-socios-demo.json — no editar a mano.

-- SINTETICO · apto_produccion=false. Cinco personas inventadas: los tres usuarios del portal y dos operadores de publicidad (quien abre el expediente y quien lo resuelve: cuatro ojos).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO usuario (id, codigo_publico, nombres, apellidos, telefono_e164, correo, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES
      ('5a5d0000-0000-4000-8000-000000000001', 'SINT-SOC-ADM', 'Admin', 'Socio Sintetico', '+59170009200', 'sint-soc-adm@example.invalid', '1990-01-01', 'ACTIVO', 'COMPLETO', 'es-BO', 'America/La_Paz', now()),
      ('5a5d0000-0000-4000-8000-000000000002', 'SINT-SOC-VEN', 'Ventas', 'Socio Sintetico', '+59170009201', 'sint-soc-ven@example.invalid', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now()),
      ('5a5d0000-0000-4000-8000-000000000003', 'SINT-SOC-ATE', 'Atencion', 'Socio Sintetico', '+59170009202', 'sint-soc-ate@example.invalid', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now()),
      ('5a5d0000-0000-4000-8000-000000000004', 'SINT-SOC-OPE', 'Operador', 'Publicidad Sintetico', '+59170009203', 'sint-soc-ope@example.invalid', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now()),
      ('5a5d0000-0000-4000-8000-000000000005', 'SINT-SOC-OP2', 'Operadora', 'Revisora Sintetica', '+59170009204', 'sint-soc-op2@example.invalid', '1990-01-01', 'ACTIVO', 'BASICO', 'es-BO', 'America/La_Paz', now())
    ON CONFLICT (codigo_publico) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · un socio de demostración con representante legal; entra POSTULADO y pasa a ACTIVO después de su expediente APROBADO (R-PUB-12).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO socio_comercial (id, razon_social, numero_documento, rubro, descripcion, email_contacto, matricula_seprec, domicilio_legal, representante_legal_id, estado, verificado_por, creado_en) VALUES
      ('5a5d0000-0000-4000-8000-0000000000a1', 'Socio de demostración · Portal', 'DEMO-SOCIO-0001', 'Hogar', 'Comercio SINTÉTICO de demostración del portal de socios.', 'demo-socio-1@ejemplo.invalid', 'DEMO-SOCIO-SEPREC-0001', 'Dirección de demostración, La Paz', '5a5d0000-0000-4000-8000-000000000001', 'POSTULADO', '5a5d0000-0000-4000-8000-000000000004', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · el anunciante del socio (lo crea la aprobación del expediente).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO anunciante (id, tipo, socio_comercial_id, razon_social_facturacion, estado, creado_en) VALUES
      ('5a5d0000-0000-4000-8000-0000000000b1', 'SOCIO_COMERCIAL', '5a5d0000-0000-4000-8000-0000000000a1', 'Socio de demostración · Portal', 'ACTIVO', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · expediente APROBADO: abierto por el operador sintético y resuelto por la operadora revisora sintética, que no es quien lo abrió ni el representante legal (cuatro ojos, R-PUB-12).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO expediente_kyb_socio (id, socio_comercial_id, estado, cribado_id, resultado_cribado, kyc_representante_aprobado, abierto_por, resuelto_por, resuelto_en, clave_idempotencia, creado_en, actualizado_en) VALUES
      ('5a5d0000-0000-4000-8000-0000000000e1', '5a5d0000-0000-4000-8000-0000000000a1', 'APROBADO', '5a5d0000-0000-4000-8000-0000000000f1', 'SIN_COINCIDENCIA', TRUE, '5a5d0000-0000-4000-8000-000000000004', '5a5d0000-0000-4000-8000-000000000005', now(), 'demo-socio-expediente-001', now(), now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · con el expediente APROBADO ya insertado, el socio de demostración pasa a ACTIVO (R-PUB-12). Solo si sigue POSTULADO: la segunda corrida no escribe nada.
UPDATE socio_comercial SET estado = 'ACTIVO'
 WHERE id = '5a5d0000-0000-4000-8000-0000000000a1' AND estado = 'POSTULADO';

-- SINTETICO · los tres documentos obligatorios VIGENTES; la clave de objeto no existe en ningún almacén y la huella es de forma.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO documento_socio_comercial (id, socio_comercial_id, tipo, clave_objeto, tipo_contenido, tamano_bytes, huella_sha256, estado, subido_por, clave_idempotencia, creado_en) VALUES
      ('5a5d0000-0000-4000-8000-0000000000d1', '5a5d0000-0000-4000-8000-0000000000a1', 'NIT', 'socios/demo/documentos/nit.pdf', 'application/pdf', 1024, '1111111111111111111111111111111111111111111111111111111111111111', 'VIGENTE', '5a5d0000-0000-4000-8000-000000000004', 'demo-socio-documento-001', now()),
      ('5a5d0000-0000-4000-8000-0000000000d2', '5a5d0000-0000-4000-8000-0000000000a1', 'MATRICULA_SEPREC', 'socios/demo/documentos/matricula_seprec.pdf', 'application/pdf', 1024, '2222222222222222222222222222222222222222222222222222222222222222', 'VIGENTE', '5a5d0000-0000-4000-8000-000000000004', 'demo-socio-documento-002', now()),
      ('5a5d0000-0000-4000-8000-0000000000d3', '5a5d0000-0000-4000-8000-0000000000a1', 'PODER_REPRESENTANTE', 'socios/demo/documentos/poder_representante.pdf', 'application/pdf', 1024, '3333333333333333333333333333333333333333333333333333333333333333', 'VIGENTE', '5a5d0000-0000-4000-8000-000000000004', 'demo-socio-documento-003', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · E7 (CU-143): quien subió los documentos de demostración figura como quien cargó el expediente, igual que en una carga real (R-PUB-30).
INSERT INTO actuacion_expediente_kyb (socio_comercial_id, realizada_por, tipo, realizada_en)
SELECT d.socio_comercial_id, d.subido_por, 'DOCUMENTO', min(d.creado_en)
  FROM documento_socio_comercial d
 WHERE d.socio_comercial_id = '5a5d0000-0000-4000-8000-0000000000a1'
   AND NOT EXISTS (SELECT 1 FROM actuacion_expediente_kyb a WHERE a.socio_comercial_id = d.socio_comercial_id AND a.realizada_por = d.subido_por AND a.tipo = 'DOCUMENTO')
 GROUP BY d.socio_comercial_id, d.subido_por;

-- SINTETICO · los tres usuarios del portal con su rol.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO representante_socio_comercial (id, socio_comercial_id, usuario_id, estado, rol, registrado_por, creado_en) VALUES
      ('5a5d0000-0000-4000-8000-0000000000c1', '5a5d0000-0000-4000-8000-0000000000a1', '5a5d0000-0000-4000-8000-000000000001', 'ACTIVO', 'ADMIN', '5a5d0000-0000-4000-8000-000000000004', now()),
      ('5a5d0000-0000-4000-8000-0000000000c2', '5a5d0000-0000-4000-8000-0000000000a1', '5a5d0000-0000-4000-8000-000000000002', 'ACTIVO', 'VENTAS', '5a5d0000-0000-4000-8000-000000000004', now()),
      ('5a5d0000-0000-4000-8000-0000000000c3', '5a5d0000-0000-4000-8000-0000000000a1', '5a5d0000-0000-4000-8000-000000000003', 'ACTIVO', 'ATENCION', '5a5d0000-0000-4000-8000-000000000004', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · ANUNCIANTE GLOBAL para los tres usuarios del portal: trae PORTAL_SOCIO; sin él entran como PARTICIPANTE y el portal responde 403. Lo firma el operador sintético.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO asignacion_rol (id, usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en, vigente_hasta) VALUES
      ('5a5d0000-0000-4000-8000-0000000002d1', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-ADM'), (SELECT id FROM rol WHERE codigo = 'ANUNCIANTE'), 'GLOBAL', NULL, (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-OPE'), now() - interval '1 hour', NULL),
      ('5a5d0000-0000-4000-8000-0000000002d2', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-VEN'), (SELECT id FROM rol WHERE codigo = 'ANUNCIANTE'), 'GLOBAL', NULL, (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-OPE'), now() - interval '1 hour', NULL),
      ('5a5d0000-0000-4000-8000-0000000002d3', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-ATE'), (SELECT id FROM rol WHERE codigo = 'ANUNCIANTE'), 'GLOBAL', NULL, (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-OPE'), now() - interval '1 hour', NULL)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- MARCADOR de TOTP (no autentica nada), igual que en 22: R-SEG-10 le exige TOTP a un rol operativo. El secreto es un literal de demostración; para entrar hay que enrolar uno real.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO factor_mfa (id, usuario_id, tipo, secreto_cifrado, activo, es_principal, confirmado_en, version_llave) VALUES
      ('5a5d0000-0000-4000-8000-0000000003d1', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-ADM'), 'TOTP', 'enc:v1:demo-totp-socio-1', TRUE, TRUE, now() - interval '1 hour', 1),
      ('5a5d0000-0000-4000-8000-0000000003d2', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-VEN'), 'TOTP', 'enc:v1:demo-totp-socio-2', TRUE, TRUE, now() - interval '1 hour', 1),
      ('5a5d0000-0000-4000-8000-0000000003d3', (SELECT id FROM usuario WHERE codigo_publico = 'SINT-SOC-ATE'), 'TOTP', 'enc:v1:demo-totp-socio-3', TRUE, TRUE, now() - interval '1 hour', 1)
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · una pieza APROBADA y una PENDIENTE de moderación (CU-112).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO pieza_creativa (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en) VALUES
      ('5a5d0000-0000-4000-8000-000000000091', '5a5d0000-0000-4000-8000-0000000000b1', 'Taza de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/hogar', 'IMAGEN', 'APROBADA', now()),
      ('5a5d0000-0000-4000-8000-000000000092', '5a5d0000-0000-4000-8000-0000000000b1', 'Jarra de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/hogar', 'IMAGEN', 'PENDIENTE', now())
    ON CONFLICT (id) DO UPDATE SET url_recurso = EXCLUDED.url_recurso
      WHERE pieza_creativa.url_recurso IS DISTINCT FROM EXCLUDED.url_recurso;
  END IF;
END $siembra$;

-- SINTETICO · E7 (CU-175): el paquete GENERAL (sin topes) de la semilla de reglas. R-PUB-31: con expediente no se publica sin paquete vigente. Si la migración ya le asignó uno, no escribe nada.
INSERT INTO paquete_asignado_socio (id, socio_comercial_id, paquete_socio_id, clave_idempotencia, vigente_desde)
SELECT '5a5d0000-0000-4000-8000-0000000000d1', '5a5d0000-0000-4000-8000-0000000000a1', 'e7000000-0000-4000-8000-000000000001', 'demo:paquete:1', now()
 WHERE NOT EXISTS (SELECT 1 FROM paquete_asignado_socio WHERE socio_comercial_id = '5a5d0000-0000-4000-8000-0000000000a1' AND vigente_hasta IS NULL);

-- SINTETICO · un producto PUBLICADA y uno BORRADOR, en BOB (precio de forma, no un parámetro comercial).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO publicacion_comercial (id, socio_comercial_id, pieza_creativa_id, categoria_id, precio, moneda, entrega_estimada_dias, vigente_desde, vigente_hasta, estado, stock_total, creada_en) VALUES
      ('5a5d0000-0000-4000-8000-000000000081', '5a5d0000-0000-4000-8000-0000000000a1', '5a5d0000-0000-4000-8000-000000000091', (SELECT id FROM categoria_comercial WHERE codigo = 'HOGAR'), '45.00', 'BOB', 3, now() - interval '1 day', NULL, 'PUBLICADA', 20, now()),
      ('5a5d0000-0000-4000-8000-000000000082', '5a5d0000-0000-4000-8000-0000000000a1', '5a5d0000-0000-4000-8000-000000000092', (SELECT id FROM categoria_comercial WHERE codigo = 'HOGAR'), '60.50', 'BOB', 5, now(), NULL, 'BORRADOR', NULL, now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · la sucursal del negocio de demostración del portal (CU-168).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO sucursal_socio (id, socio_comercial_id, nombre, direccion, ciudad, referencia, latitud, longitud, horario, estado, clave_idempotencia, creada_en, actualizada_en) VALUES
      ('5a5d0000-0000-4000-8000-000000000201', '5a5d0000-0000-4000-8000-0000000000a1', 'Sopocachi', 'Calle de demostración 505', 'La Paz', NULL, '-16.510850', '-68.129410', '[{"dia":1,"abre":"08:30","cierra":"12:30"},{"dia":2,"abre":"08:30","cierra":"12:30"},{"dia":3,"abre":"08:30","cierra":"12:30"},{"dia":4,"abre":"08:30","cierra":"12:30"},{"dia":5,"abre":"08:30","cierra":"12:30"},{"dia":1,"abre":"14:30","cierra":"18:30"},{"dia":2,"abre":"14:30","cierra":"18:30"},{"dia":3,"abre":"14:30","cierra":"18:30"},{"dia":4,"abre":"14:30","cierra":"18:30"},{"dia":5,"abre":"14:30","cierra":"18:30"},{"dia":6,"abre":"09:00","cierra":"13:00"}]'::jsonb, 'ACTIVA', 'demo-sucursal-5a5d0000-01', now(), now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · expediente APROBADO de los tres aliados de demostración (semilla 21). La tienda solo muestra y vende lo de un negocio verificado (R-PUB-12): sin esto sus productos no aparecen.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO expediente_kyb_socio (id, socio_comercial_id, estado, cribado_id, resultado_cribado, kyc_representante_aprobado, abierto_por, resuelto_por, resuelto_en, clave_idempotencia, creado_en, actualizado_en) VALUES
      ('5a5d0000-0000-4000-8000-0000000001e1', 'c47a0000-0000-4000-8000-0000000000a1', 'APROBADO', '5a5d0000-0000-4000-8000-0000000001f1', 'SIN_COINCIDENCIA', TRUE, '5a5d0000-0000-4000-8000-000000000004', '5a5d0000-0000-4000-8000-000000000005', now(), 'demo-aliado-expediente-001', now(), now()),
      ('5a5d0000-0000-4000-8000-0000000001e2', 'c47a0000-0000-4000-8000-0000000000a2', 'APROBADO', '5a5d0000-0000-4000-8000-0000000001f2', 'SIN_COINCIDENCIA', TRUE, '5a5d0000-0000-4000-8000-000000000004', '5a5d0000-0000-4000-8000-000000000005', now(), 'demo-aliado-expediente-002', now(), now()),
      ('5a5d0000-0000-4000-8000-0000000001e3', 'c47a0000-0000-4000-8000-0000000000a3', 'APROBADO', '5a5d0000-0000-4000-8000-0000000001f3', 'SIN_COINCIDENCIA', TRUE, '5a5d0000-0000-4000-8000-000000000004', '5a5d0000-0000-4000-8000-000000000005', now(), 'demo-aliado-expediente-003', now(), now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · el paquete GENERAL de los tres aliados de demostración: con expediente no se publica sin paquete vigente (R-PUB-31). Si ya tienen uno, no escribe nada.
INSERT INTO paquete_asignado_socio (id, socio_comercial_id, paquete_socio_id, clave_idempotencia, vigente_desde)
SELECT ('5a5d0000-0000-4000-8000-0000000001d' || n)::uuid, ('c47a0000-0000-4000-8000-0000000000a' || n)::uuid, 'e7000000-0000-4000-8000-000000000001', 'demo:paquete:aliado:' || n, now()
  FROM generate_series(1, 3) AS n
 WHERE NOT EXISTS (SELECT 1 FROM paquete_asignado_socio p WHERE p.socio_comercial_id = ('c47a0000-0000-4000-8000-0000000000a' || n)::uuid AND p.vigente_hasta IS NULL);
