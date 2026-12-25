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

-- SINTETICO · E7 (CU-175): los aliados de demostración ya operan, así que llevan el paquete GENERAL (sin topes). Con uno vigente no escribe nada.
INSERT INTO paquete_asignado_socio (socio_comercial_id, paquete_socio_id, clave_idempotencia, vigente_desde)
SELECT s.id, 'e7000000-0000-4000-8000-000000000001', 'demo:paquete:' || s.id, now()
  FROM socio_comercial s
 WHERE s.id IN ('c47a0000-0000-4000-8000-0000000000a1', 'c47a0000-0000-4000-8000-0000000000a2', 'c47a0000-0000-4000-8000-0000000000a3')
   AND NOT EXISTS (SELECT 1 FROM paquete_asignado_socio a WHERE a.socio_comercial_id = s.id AND a.vigente_hasta IS NULL);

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
      ('c47a0000-0000-4000-8000-0000000000c1', 'c47a0000-0000-4000-8000-0000000000b1', 'Canasta familiar de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/almacen', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c2', 'c47a0000-0000-4000-8000-0000000000b1', 'Bolsa de verduras de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/almacen', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c3', 'c47a0000-0000-4000-8000-0000000000b2', 'Auriculares de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/tecnologia', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c4', 'c47a0000-0000-4000-8000-0000000000b2', 'Teléfono de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/tecnologia', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-0000000000c5', 'c47a0000-0000-4000-8000-0000000000b3', 'Juego de ollas de demostración', 'Producto SINTÉTICO de demostración: no existe ni se vende.', 'demo/hogar', 'IMAGEN', 'APROBADA', now())
    ON CONFLICT (id) DO UPDATE SET url_recurso = EXCLUDED.url_recurso
      WHERE pieza_creativa.url_recurso IS DISTINCT FROM EXCLUDED.url_recurso;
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

-- SINTETICO · sucursales de demostración (CU-168): direcciones inventadas y coordenadas de zonas públicas de La Paz, El Alto y Santa Cruz, para probar «cerca de mí». El aliado 3 tiene una sin horario cargado.
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO sucursal_socio (id, socio_comercial_id, nombre, direccion, ciudad, referencia, latitud, longitud, horario, estado, clave_idempotencia, creada_en, actualizada_en) VALUES
      ('c47a0000-0000-4000-8000-000000000201', 'c47a0000-0000-4000-8000-0000000000a1', 'Centro', 'Calle de demostración 101', 'La Paz', 'Local de demostración: no existe', '-16.495545', '-68.133623', '[{"dia":1,"abre":"08:30","cierra":"12:30"},{"dia":2,"abre":"08:30","cierra":"12:30"},{"dia":3,"abre":"08:30","cierra":"12:30"},{"dia":4,"abre":"08:30","cierra":"12:30"},{"dia":5,"abre":"08:30","cierra":"12:30"},{"dia":1,"abre":"14:30","cierra":"18:30"},{"dia":2,"abre":"14:30","cierra":"18:30"},{"dia":3,"abre":"14:30","cierra":"18:30"},{"dia":4,"abre":"14:30","cierra":"18:30"},{"dia":5,"abre":"14:30","cierra":"18:30"},{"dia":6,"abre":"09:00","cierra":"13:00"}]'::jsonb, 'ACTIVA', 'demo-sucursal-c47a0000-01', now(), now()),
      ('c47a0000-0000-4000-8000-000000000202', 'c47a0000-0000-4000-8000-0000000000a1', 'El Alto', 'Avenida de demostración 202', 'El Alto', NULL, '-16.504720', '-68.163020', '[{"dia":1,"abre":"09:00","cierra":"19:00"},{"dia":2,"abre":"09:00","cierra":"19:00"},{"dia":3,"abre":"09:00","cierra":"19:00"},{"dia":4,"abre":"09:00","cierra":"19:00"},{"dia":5,"abre":"09:00","cierra":"19:00"},{"dia":6,"abre":"09:00","cierra":"19:00"}]'::jsonb, 'ACTIVA', 'demo-sucursal-c47a0000-02', now(), now()),
      ('c47a0000-0000-4000-8000-000000000203', 'c47a0000-0000-4000-8000-0000000000a2', 'Zona Sur', 'Calle de demostración 303', 'La Paz', NULL, '-16.541230', '-68.077910', '[{"dia":1,"abre":"09:00","cierra":"19:00"},{"dia":2,"abre":"09:00","cierra":"19:00"},{"dia":3,"abre":"09:00","cierra":"19:00"},{"dia":4,"abre":"09:00","cierra":"19:00"},{"dia":5,"abre":"09:00","cierra":"19:00"},{"dia":6,"abre":"09:00","cierra":"19:00"}]'::jsonb, 'ACTIVA', 'demo-sucursal-c47a0000-03', now(), now()),
      ('c47a0000-0000-4000-8000-000000000204', 'c47a0000-0000-4000-8000-0000000000a3', 'Santa Cruz', 'Avenida de demostración 404', 'Santa Cruz de la Sierra', NULL, '-17.783327', '-63.182140', '[]'::jsonb, 'ACTIVA', 'demo-sucursal-c47a0000-04', now(), now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · las fotos adicionales, cada una con su pieza ya APROBADA (CU-147).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO pieza_creativa (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en) VALUES
      ('c47a0000-0000-4000-8000-000000000101', 'c47a0000-0000-4000-8000-0000000000b1', 'Canasta familiar de demostración', 'Con su bolsa', 'demo/hogar', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-000000000102', 'c47a0000-0000-4000-8000-0000000000b1', 'Canasta familiar de demostración', 'De costado', 'demo/almacen', 'IMAGEN', 'APROBADA', now()),
      ('c47a0000-0000-4000-8000-000000000103', 'c47a0000-0000-4000-8000-0000000000b3', 'Juego de ollas de demostración', 'En la caja', 'demo/almacen', 'IMAGEN', 'APROBADA', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;

-- SINTETICO · dos fotos más para la canasta y una para las ollas (R-PUB-18).
DO $siembra$
BEGIN
  IF current_setting('app.dev_sembrado', true) IS DISTINCT FROM 'si' THEN
    INSERT INTO publicacion_imagen (id, publicacion_comercial_id, pieza_creativa_id, orden, texto_alternativo, creada_en) VALUES
      ('c47a0000-0000-4000-8000-000000000301', 'c47a0000-0000-4000-8000-0000000000d1', 'c47a0000-0000-4000-8000-000000000101', 1, 'Con su bolsa', now()),
      ('c47a0000-0000-4000-8000-000000000302', 'c47a0000-0000-4000-8000-0000000000d1', 'c47a0000-0000-4000-8000-000000000102', 2, 'De costado', now()),
      ('c47a0000-0000-4000-8000-000000000303', 'c47a0000-0000-4000-8000-0000000000d5', 'c47a0000-0000-4000-8000-000000000103', 1, 'En la caja', now())
    ON CONFLICT (id) DO NOTHING;
  END IF;
END $siembra$;
