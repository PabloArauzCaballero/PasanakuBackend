-- Catálogo de aliados de DEMOSTRACIÓN para la pestaña Tienda de la app (CORR-C H4): tres socios comerciales, sus anunciantes, cinco piezas APROBADAS y cinco publicaciones PUBLICADAS. Todo es SINTÉTICO: ningún comercio, producto ni precio existe.
-- GENERADO desde infra/seeders/dev/21-catalogo-aliados-demo.json — no editar a mano.

-- SINTETICO · tres aliados de demostración, ACTIVOS (como si Operaciones los hubiera verificado, CU-110). MKT Ola 1 (L1): descripción pública SINTÉTICA para la página del socio (CU-140); `actualizar` la completa en las bases ya sembradas sin tocar nada más.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO socio_comercial (id, razon_social, numero_documento, rubro, descripcion, email_contacto, estado, creado_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000a1', 'Aliado de demostración 1 · Almacén', 'DEMO-ALIADO-0001', 'Almacén', 'Aliado de DEMOSTRACIÓN: almacén de barrio con canastas y verduras. Texto sintético.', 'demo-aliado-1@ejemplo.invalid', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000a2', 'Aliado de demostración 2 · Tecnología', 'DEMO-ALIADO-0002', 'Tecnología', 'Aliado de DEMOSTRACIÓN: tecnología para el hogar. Texto sintético.', 'demo-aliado-2@ejemplo.invalid', 'ACTIVO', now()),
      ('c47a0000-0000-4000-8000-0000000000a3', 'Aliado de demostración 3 · Hogar', 'DEMO-ALIADO-0003', 'Hogar', 'Aliado de DEMOSTRACIÓN: artículos de cocina y hogar. Texto sintético.', 'demo-aliado-3@ejemplo.invalid', 'ACTIVO', now())
    ON CONFLICT (id) DO UPDATE SET descripcion = EXCLUDED.descripcion
      WHERE socio_comercial.descripcion IS DISTINCT FROM EXCLUDED.descripcion;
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

-- SINTETICO · lo que se ve en la Tienda: PUBLICADAS desde ayer, sin fin de vigencia. Precios de forma, no comerciales. MKT Ola 1 (L1): cada oferta de demostración en su categoría de la tienda, referida por CÓDIGO del catálogo interno (semilla mínima 27, R-PUB-09); `actualizar` la asigna también en las bases ya sembradas. R0 #616 hallazgo 8: la 27 está en el PR #622 (borrador, espera el OK de Pablo, D7) y la demo NO la exige: sin ella la subconsulta da NULL y la oferta queda SIN categoría, declarado; `catalogo_aliados_test.sh` lo avisa y FALLA si los códigos existen y aun así una oferta demo queda sin categoría.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO publicacion_comercial (id, socio_comercial_id, pieza_creativa_id, categoria_id, precio, moneda, entrega_estimada_dias, vigente_desde, vigente_hasta, estado, creada_en) VALUES
      ('c47a0000-0000-4000-8000-0000000000d1', 'c47a0000-0000-4000-8000-0000000000a1', 'c47a0000-0000-4000-8000-0000000000c1', (SELECT id FROM categoria_comercial WHERE codigo = 'ALMACEN'), '85.00', 'BOB', 2, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d2', 'c47a0000-0000-4000-8000-0000000000a1', 'c47a0000-0000-4000-8000-0000000000c2', (SELECT id FROM categoria_comercial WHERE codigo = 'ALMACEN'), '40.00', 'BOB', 1, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d3', 'c47a0000-0000-4000-8000-0000000000a2', 'c47a0000-0000-4000-8000-0000000000c3', (SELECT id FROM categoria_comercial WHERE codigo = 'TECNOLOGIA'), '320.00', 'BOB', 5, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d4', 'c47a0000-0000-4000-8000-0000000000a2', 'c47a0000-0000-4000-8000-0000000000c4', (SELECT id FROM categoria_comercial WHERE codigo = 'TECNOLOGIA'), '1250.00', 'BOB', 7, now() - interval '1 day', NULL, 'PUBLICADA', now()),
      ('c47a0000-0000-4000-8000-0000000000d5', 'c47a0000-0000-4000-8000-0000000000a3', 'c47a0000-0000-4000-8000-0000000000c5', (SELECT id FROM categoria_comercial WHERE codigo = 'HOGAR'), '460.50', 'BOB', 4, now() - interval '1 day', NULL, 'PUBLICADA', now())
    ON CONFLICT (id) DO UPDATE SET categoria_id = EXCLUDED.categoria_id
      WHERE publicacion_comercial.categoria_id IS DISTINCT FROM EXCLUDED.categoria_id;
  END IF;
END $siembra$;
