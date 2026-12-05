-- Catálogo de aliados de DEMOSTRACIÓN para la pestaña Tienda de la app (CORR-C H4): tres socios comerciales, sus anunciantes, cinco piezas APROBADAS y cinco publicaciones PUBLICADAS. Todo es SINTÉTICO: ningún comercio, producto ni precio existe.
-- GENERADO desde infra/seeders/dev/21-catalogo-aliados-demo.json — no editar a mano.

-- SINTETICO · tres aliados de demostración, ACTIVOS (como si Operaciones los hubiera verificado, CU-110).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO socio_comercial (id, razon_social, numero_documento, rubro, email_contacto, estado, creado_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000a1', 'Aliado de demostración 1 · Almacén', 'DEMO-ALIADO-0001', 'Almacén', 'demo-aliado-1@ejemplo.invalid', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000a2', 'Aliado de demostración 2 · Tecnología', 'DEMO-ALIADO-0002', 'Tecnología', 'demo-aliado-2@ejemplo.invalid', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000a3', 'Aliado de demostración 3 · Hogar', 'DEMO-ALIADO-0003', 'Hogar', 'demo-aliado-3@ejemplo.invalid', 'ACTIVO', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · el anunciante de cada aliado (tipo SOCIO_COMERCIAL, R-PUB-01).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO anunciante (id, tipo, socio_comercial_id, razon_social_facturacion, estado, creado_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000b1', 'SOCIO_COMERCIAL', 'c47a0000-0000-4000-8000-0000000000a1', 'Aliado de demostración 1 · Almacén', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000b2', 'SOCIO_COMERCIAL', 'c47a0000-0000-4000-8000-0000000000a2', 'Aliado de demostración 2 · Tecnología', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000b3', 'SOCIO_COMERCIAL', 'c47a0000-0000-4000-8000-0000000000a3', 'Aliado de demostración 3 · Hogar', 'ACTIVO', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · piezas ya APROBADAS (moderación previa, R-PUB-04), sin pasar por CU-112.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO pieza_creativa (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000c1', 'c47a0000-0000-4000-8000-0000000000b1', 'Canasta familiar de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'https://imagenes.ejemplo.invalid/demo/c1.png', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c2', 'c47a0000-0000-4000-8000-0000000000b1', 'Bolsa de verduras de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'https://imagenes.ejemplo.invalid/demo/c2.png', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c3', 'c47a0000-0000-4000-8000-0000000000b2', 'Auriculares de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'https://imagenes.ejemplo.invalid/demo/c3.png', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c4', 'c47a0000-0000-4000-8000-0000000000b2', 'Teléfono de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'https://imagenes.ejemplo.invalid/demo/c4.png', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c5', 'c47a0000-0000-4000-8000-0000000000b3', 'Juego de ollas de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'https://imagenes.ejemplo.invalid/demo/c5.png', 'IMAGEN', 'APROBADA', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · lo que se ve en la Tienda: PUBLICADAS desde ayer, sin fin de vigencia. Precios de forma, no comerciales.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO publicacion_comercial (id, socio_comercial_id, pieza_creativa_id, precio, moneda, entrega_estimada_dias, vigente_desde, vigente_hasta, estado, creada_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000d1', 'c47a0000-0000-4000-8000-0000000000a1', 'c47a0000-0000-4000-8000-0000000000c1', '85.00', 'BOB', 2, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d2', 'c47a0000-0000-4000-8000-0000000000a1', 'c47a0000-0000-4000-8000-0000000000c2', '40.00', 'BOB', 1, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d3', 'c47a0000-0000-4000-8000-0000000000a2', 'c47a0000-0000-4000-8000-0000000000c3', '320.00', 'BOB', 5, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d4', 'c47a0000-0000-4000-8000-0000000000a2', 'c47a0000-0000-4000-8000-0000000000c4', '1250.00', 'BOB', 7, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d5', 'c47a0000-0000-4000-8000-0000000000a3', 'c47a0000-0000-4000-8000-0000000000c5', '460.50', 'BOB', 4, now() - interval '1 day', NULL, 'PUBLICADA', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;
