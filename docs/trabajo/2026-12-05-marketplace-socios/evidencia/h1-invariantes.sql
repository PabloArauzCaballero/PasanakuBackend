-- Invariantes R-PUB-09/10/11 en tres niveles (correcto, límite, inválido), contra PostgreSQL real.
-- Todo en una transacción con ROLLBACK: no deja filas. Datos SINTÉTICOS: compras generadas acá sobre la
-- semilla de dev (app.entorno = dev) y una categoría PRUEBA_SINTETICA creada y descartada en la misma
-- transacción (la semilla de categorías salió de este PR, hallazgo 1 de R0 #613).
-- Ampliada por R0 #613 (hallazgos 3, 4, 5 y 7): un caso por cada estado no habilitante en reseña y
-- sugerencia, socio y publicación distintos con compra ELEGIBLE, UPDATE que intentan eludir R-PUB-10/11,
-- y la respuesta del socio con su clave, única y no editable.
-- Los mutantes (evidencia/r0-arreglos-mutantes.sh) corren este mismo archivo dentro de su transacción.
\set ON_ERROR_STOP on
\pset footer off
BEGIN;
SET search_path TO publicidad, identidad, public;
CREATE TEMP TABLE r(n serial, caso text, nivel text, resultado text);
CREATE TEMP TABLE ctx AS
SELECT p.id AS pub, p.socio_comercial_id AS socio, p.precio, p.moneda,
       (SELECT q.id FROM publicacion_comercial q
         WHERE q.socio_comercial_id = p.socio_comercial_id AND q.id <> p.id ORDER BY q.id LIMIT 1) AS pub2,
       (SELECT id FROM identidad.usuario ORDER BY id LIMIT 1) AS u1,
       (SELECT id FROM identidad.usuario ORDER BY id OFFSET 1 LIMIT 1) AS u2,
       (SELECT id FROM socio_comercial WHERE id <> p.socio_comercial_id ORDER BY id LIMIT 1) AS otro_socio,
       gen_random_uuid() AS c_pagada, gen_random_uuid() AS c_entregada, gen_random_uuid() AS c_retenida,
       gen_random_uuid() AS c_pagada2, gen_random_uuid() AS c_pendiente, gen_random_uuid() AS c_rechazada,
       gen_random_uuid() AS c_liberada, gen_random_uuid() AS c_fallida
  FROM publicacion_comercial p
 WHERE (SELECT count(*) FROM publicacion_comercial q WHERE q.socio_comercial_id = p.socio_comercial_id) >= 2
 ORDER BY p.id LIMIT 1;
INSERT INTO compra_a_aliado (id, publicacion_comercial_id, socio_comercial_id, comprada_por, cuenta_billetera_id, retencion_id, monto, moneda, estado, clave_idempotencia, actualizada_en)
SELECT c_pagada, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'PAGADA', 'prueba-c1', now() FROM ctx
UNION ALL SELECT c_entregada, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'ENTREGA_CONFIRMADA', 'prueba-c2', now() FROM ctx
UNION ALL SELECT c_retenida, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'RETENIDA', 'prueba-c3', now() FROM ctx
UNION ALL SELECT c_pagada2, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'PAGADA', 'prueba-c4', now() FROM ctx
UNION ALL SELECT c_pendiente, pub, socio, u1, gen_random_uuid(), NULL, precio, moneda, 'PENDIENTE_RETENCION', 'prueba-c5', now() FROM ctx
UNION ALL SELECT c_rechazada, pub, socio, u1, gen_random_uuid(), NULL, precio, moneda, 'RECHAZADA', 'prueba-c6', now() FROM ctx
UNION ALL SELECT c_liberada, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'LIBERADA', 'prueba-c7', now() FROM ctx
UNION ALL SELECT c_fallida, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'PAGO_FALLIDO', 'prueba-c8', now() FROM ctx;
INSERT INTO categoria_comercial (codigo, nombre, orden, icono_clave, activa)
VALUES ('PRUEBA_SINTETICA', 'Categoría sintética de prueba', 999, 'prueba_sintetica', true);

CREATE OR REPLACE FUNCTION pg_temp.probar(caso text, nivel text, sentencia text, espera text) RETURNS void AS $$
BEGIN
  BEGIN
    EXECUTE sentencia;
    INSERT INTO r (caso, nivel, resultado) VALUES (caso, nivel, CASE WHEN espera = 'ok' THEN 'PASS (aceptó)' ELSE 'FAIL: se esperaba rechazo ' || espera END);
  EXCEPTION WHEN OTHERS THEN
    INSERT INTO r (caso, nivel, resultado) VALUES (caso, nivel, CASE WHEN espera <> 'ok' AND SQLERRM LIKE '%' || espera || '%' THEN 'PASS rechazo: ' || left(SQLERRM, 90) ELSE 'FAIL: ' || left(SQLERRM, 90) END);
  END;
END $$ LANGUAGE plpgsql;

-- Plantillas: una reseña y una sugerencia con la compra, publicación, socio, autor y clave del caso.
CREATE OR REPLACE FUNCTION pg_temp.resena(compra uuid, pub uuid, socio uuid, autor uuid, clave text) RETURNS text AS $$
  SELECT format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,4,4,'PUBLICADA',%L,now())$q$, compra, pub, socio, autor, clave)
$$ LANGUAGE sql;
CREATE OR REPLACE FUNCTION pg_temp.sugerencia(compra uuid, socio uuid, autor uuid, clave text) RETURNS text AS $$
  SELECT format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'PRODUCTO',4,'x','RECIBIDA',%L)$q$, socio, compra, autor, clave)
$$ LANGUAGE sql;

-- R-PUB-10 · reseña: inserción
SELECT pg_temp.probar('reseña de quien compró, compra PAGADA', 'correcto', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, texto, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,5,4,'Llegó bien','PUBLICADA','r1',now())$q$, c_pagada, pub, socio, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('reseña con compra ENTREGA_CONFIRMADA y estrellas 1/1', 'límite', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,1,1,'PUBLICADA','r2',now())$q$, c_entregada, pub, socio, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('segunda reseña de la misma compra', 'límite', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,3,3,'PUBLICADA','r3',now())$q$, c_pagada, pub, socio, u1), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('estrellas 6', 'inválido', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,6,3,'PUBLICADA','r4',now())$q$, c_pagada2, pub, socio, u1), 'ck_resena_compra_estrellas_producto') FROM ctx;
SELECT pg_temp.probar('estrellas 0 al socio', 'inválido', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,3,0,'PUBLICADA','r5',now())$q$, c_pagada2, pub, socio, u1), 'ck_resena_compra_estrellas_socio') FROM ctx;
SELECT pg_temp.probar('reseña de compra RETENIDA (sin entrega)', 'inválido', pg_temp.resena(c_retenida, pub, socio, u1, 'r6'), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña de compra PENDIENTE_RETENCION', 'inválido', pg_temp.resena(c_pendiente, pub, socio, u1, 'r6b'), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña de compra RECHAZADA', 'inválido', pg_temp.resena(c_rechazada, pub, socio, u1, 'r6c'), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña de compra LIBERADA', 'inválido', pg_temp.resena(c_liberada, pub, socio, u1, 'r6d'), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña de compra PAGO_FALLIDO', 'inválido', pg_temp.resena(c_fallida, pub, socio, u1, 'r6e'), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña de otra persona sobre compra ajena', 'inválido', pg_temp.resena(c_entregada, pub, socio, u2, 'r7'), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña con socio distinto sobre compra ELEGIBLE', 'inválido', pg_temp.resena(c_pagada2, pub, otro_socio, u1, 'r8'), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña con otra publicación del mismo socio sobre compra ELEGIBLE', 'inválido', pg_temp.resena(c_pagada2, pub2, socio, u1, 'r8b'), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña de compra inexistente', 'inválido', pg_temp.resena(gen_random_uuid(), pub, socio, u1, 'r8c'), 'R-PUB-10') FROM ctx;

-- R-PUB-10 · reseña: UPDATE que intentan eludir la elegibilidad
SELECT pg_temp.probar('UPDATE que cambia el autor', 'inválido', format($q$UPDATE resena_compra SET escrita_por = %L WHERE clave_idempotencia = 'r1'$q$, u2), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('UPDATE que cambia la publicación', 'inválido', format($q$UPDATE resena_compra SET publicacion_comercial_id = %L WHERE clave_idempotencia = 'r1'$q$, pub2), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('UPDATE que cambia la clave de idempotencia', 'inválido', $q$UPDATE resena_compra SET clave_idempotencia = 'r1-otra' WHERE clave_idempotencia = 'r1'$q$, 'R-PUB-10');
SELECT pg_temp.probar('UPDATE que cambia el socio', 'inválido', format($q$UPDATE resena_compra SET socio_comercial_id = %L WHERE clave_idempotencia = 'r1'$q$, otro_socio), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('UPDATE que cambia la compra', 'inválido', format($q$UPDATE resena_compra SET compra_a_aliado_id = %L WHERE clave_idempotencia = 'r1'$q$, c_pagada2), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('UPDATE del estado de moderación (lo que sí cambia)', 'correcto', $q$UPDATE resena_compra SET estado_moderacion = 'EN_REVISION', actualizada_en = now() WHERE clave_idempotencia = 'r2'$q$, 'ok');

-- R-PUB-10 · respuesta del socio: cuatro columnas juntas, clave única, una sola y no editable (A8)
SELECT pg_temp.probar('respuesta del socio sin quién ni cuándo', 'inválido', $q$UPDATE resena_compra SET respuesta_socio = 'Gracias' WHERE clave_idempotencia = 'r1'$q$, 'ck_resena_compra_respuesta');
SELECT pg_temp.probar('respuesta del socio sin su clave', 'inválido', format($q$UPDATE resena_compra SET respuesta_socio = 'Gracias', respondida_por = %L, respondida_en = now() WHERE clave_idempotencia = 'r1'$q$, u2), 'ck_resena_compra_respuesta') FROM ctx;
SELECT pg_temp.probar('respuesta del socio completa con clave', 'correcto', format($q$UPDATE resena_compra SET respuesta_socio = 'Gracias', respondida_por = %L, respondida_en = now(), clave_respuesta = 'resp-1', actualizada_en = now() WHERE clave_idempotencia = 'r1'$q$, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('otra respuesta con la misma clave', 'límite', format($q$UPDATE resena_compra SET respuesta_socio = 'Gracias', respondida_por = %L, respondida_en = now(), clave_respuesta = 'resp-1' WHERE clave_idempotencia = 'r2'$q$, u2), 'uq_resena_compra_clave_respuesta') FROM ctx;
SELECT pg_temp.probar('sobrescribir una respuesta ya escrita', 'inválido', $q$UPDATE resena_compra SET respuesta_socio = 'Otra cosa', respondida_en = now() WHERE clave_idempotencia = 'r1'$q$, 'R-PUB-10');
SELECT pg_temp.probar('cambiar la clave de una respuesta ya escrita', 'inválido', $q$UPDATE resena_compra SET clave_respuesta = 'resp-otra' WHERE clave_idempotencia = 'r1'$q$, 'R-PUB-10');
SELECT pg_temp.probar('borrar una respuesta ya escrita', 'inválido', $q$UPDATE resena_compra SET respuesta_socio = NULL, respondida_por = NULL, respondida_en = NULL, clave_respuesta = NULL WHERE clave_idempotencia = 'r1'$q$, 'R-PUB-10');

-- R1-613 hallazgo 2: la respuesta no se edita aunque solo cambie quien o cuando respondio
SELECT pg_temp.probar('cambiar solo quien respondio', 'inválido', format($q$UPDATE resena_compra SET respondida_por = %L WHERE clave_idempotencia = 'r1'$q$, u1), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('cambiar solo cuando se respondio', 'inválido', $q$UPDATE resena_compra SET respondida_en = now() - interval '1 day' WHERE clave_idempotencia = 'r1'$q$, 'R-PUB-10');
SELECT pg_temp.probar('respuesta sin respondida_en', 'inválido', format($q$UPDATE resena_compra SET respuesta_socio = 'Hola', respondida_por = %L, clave_respuesta = 'resp-9' WHERE clave_idempotencia = 'r2'$q$, u2), 'ck_resena_compra_respuesta') FROM ctx;

-- R-PUB-10 · denuncia: una por persona y reseña, con su clave
SELECT pg_temp.probar('denuncia de una reseña', 'correcto', format($q$INSERT INTO denuncia_resena (resena_compra_id, denunciada_por, motivo, estado, clave_idempotencia) SELECT id, %L, 'SPAM', 'ABIERTA', 'd1' FROM resena_compra WHERE clave_idempotencia = 'r1'$q$, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('misma persona denuncia dos veces', 'límite', format($q$INSERT INTO denuncia_resena (resena_compra_id, denunciada_por, motivo, estado, clave_idempotencia) SELECT id, %L, 'FALSA', 'ABIERTA', 'd2' FROM resena_compra WHERE clave_idempotencia = 'r1'$q$, u2), 'uq_denuncia_resena_denunciante') FROM ctx;
SELECT pg_temp.probar('denuncia con una clave ya usada', 'límite', format($q$INSERT INTO denuncia_resena (resena_compra_id, denunciada_por, motivo, estado, clave_idempotencia) SELECT id, %L, 'FALSA', 'ABIERTA', 'd1' FROM resena_compra WHERE clave_idempotencia = 'r2'$q$, u2), 'uq_denuncia_resena_clave_idempotencia') FROM ctx;
SELECT pg_temp.probar('denuncia sin clave', 'inválido', format($q$INSERT INTO denuncia_resena (resena_compra_id, denunciada_por, motivo, estado) SELECT id, %L, 'SPAM', 'ABIERTA' FROM resena_compra WHERE clave_idempotencia = 'r2'$q$, u2), 'clave_idempotencia') FROM ctx;
SELECT pg_temp.probar('denuncia con motivo fuera del catálogo', 'inválido', format($q$INSERT INTO denuncia_resena (resena_compra_id, denunciada_por, motivo, estado, clave_idempotencia) SELECT id, %L, 'ME_CAE_MAL', 'ABIERTA', 'd3' FROM resena_compra WHERE clave_idempotencia = 'r2'$q$, u2), 'ck_denuncia_resena_motivo') FROM ctx;
SELECT pg_temp.probar('la denuncia no cambia el estado de la reseña (A11)', 'correcto', $q$DO $d$ BEGIN IF (SELECT estado_moderacion FROM resena_compra WHERE clave_idempotencia = 'r1') <> 'PUBLICADA' THEN RAISE EXCEPTION 'la reseña denunciada dejó de estar PUBLICADA'; END IF; END $d$$q$, 'ok');

-- R-PUB-11 · sugerencia: inserción
SELECT pg_temp.probar('sugerencia de cliente con compra entregada', 'correcto', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'PRODUCTO',5,'Traigan café de Caranavi','RECIBIDA','s1')$q$, socio, c_pagada, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('sugerencia con compra ENTREGA_CONFIRMADA', 'límite', pg_temp.sugerencia(c_entregada, socio, u1, 's1b'), 'ok') FROM ctx;
SELECT pg_temp.probar('sugerencia con la misma clave', 'límite', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'MEJORA',1,'otra','RECIBIDA','s1')$q$, socio, c_entregada, u1), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('sugerencia de quien no compró', 'inválido', pg_temp.sugerencia(c_pagada, socio, u2, 's2'), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia con compra RETENIDA', 'inválido', pg_temp.sugerencia(c_retenida, socio, u1, 's3'), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia con compra PENDIENTE_RETENCION', 'inválido', pg_temp.sugerencia(c_pendiente, socio, u1, 's3b'), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia con compra RECHAZADA', 'inválido', pg_temp.sugerencia(c_rechazada, socio, u1, 's3c'), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia con compra LIBERADA', 'inválido', pg_temp.sugerencia(c_liberada, socio, u1, 's3d'), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia con compra PAGO_FALLIDO', 'inválido', pg_temp.sugerencia(c_fallida, socio, u1, 's3e'), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia a otro socio', 'inválido', pg_temp.sugerencia(c_pagada, otro_socio, u1, 's4'), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia con 0 estrellas', 'inválido', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'PRODUCTO',0,'x','RECIBIDA','s5')$q$, socio, c_pagada, u1), 'ck_sugerencia_socio_estrellas') FROM ctx;

-- R-PUB-11 · sugerencia: UPDATE que intentan eludir la elegibilidad (hallazgo 4)
SELECT pg_temp.probar('UPDATE de sugerencia que cambia el autor a alguien sin compras', 'inválido', format($q$UPDATE sugerencia_socio SET sugerida_por = %L WHERE clave_idempotencia = 's1'$q$, u2), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('UPDATE de sugerencia que cambia a una compra RETENIDA', 'inválido', format($q$UPDATE sugerencia_socio SET compra_a_aliado_id = %L WHERE clave_idempotencia = 's1b'$q$, c_retenida), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('UPDATE de sugerencia que cambia el socio', 'inválido', format($q$UPDATE sugerencia_socio SET socio_comercial_id = %L WHERE clave_idempotencia = 's1'$q$, otro_socio), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('UPDATE de sugerencia que cambia la clave', 'inválido', $q$UPDATE sugerencia_socio SET clave_idempotencia = 's1-otra' WHERE clave_idempotencia = 's1'$q$, 'R-PUB-11');
SELECT pg_temp.probar('UPDATE de sugerencia a LEIDA (lo que sí cambia)', 'correcto', $q$UPDATE sugerencia_socio SET estado = 'LEIDA' WHERE clave_idempotencia = 's1'$q$, 'ok');

-- R-PUB-09 · categorías (sobre la categoría sintética de esta transacción)
SELECT pg_temp.probar('categoría con código en minúsculas', 'inválido', $q$INSERT INTO categoria_comercial (codigo, nombre, orden, icono_clave, activa) VALUES ('cafe','Café',150,'cafe',true)$q$, 'ck_categoria_comercial_codigo');
SELECT pg_temp.probar('publicación con categoría inexistente', 'inválido', $q$UPDATE publicacion_comercial SET categoria_id = gen_random_uuid() WHERE id = (SELECT pub FROM ctx)$q$, 'foreign key');
SELECT pg_temp.probar('publicación con la categoría sintética', 'correcto', $q$UPDATE publicacion_comercial SET categoria_id = (SELECT id FROM categoria_comercial WHERE codigo = 'PRUEBA_SINTETICA') WHERE id = (SELECT pub FROM ctx)$q$, 'ok');

SELECT n, caso, nivel, resultado FROM r ORDER BY n;
SELECT count(*) FILTER (WHERE resultado LIKE 'PASS%') AS pass, count(*) FILTER (WHERE resultado LIKE 'FAIL%') AS fail FROM r;
SELECT publicidad.normalizar_busqueda('Café de CARANAVÍ') AS normalizado;
SET LOCAL enable_seqscan = off;
EXPLAIN (COSTS OFF) SELECT id FROM pieza_creativa WHERE publicidad.normalizar_busqueda(titulo || ' ' || coalesce(texto, '')) LIKE '%' || publicidad.normalizar_busqueda('cafe') || '%';
ROLLBACK;
