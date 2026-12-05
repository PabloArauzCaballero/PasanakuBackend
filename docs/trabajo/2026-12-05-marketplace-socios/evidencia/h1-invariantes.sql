\set ON_ERROR_STOP on
\pset footer off
BEGIN;
SET search_path TO publicidad, identidad, public;
CREATE TEMP TABLE r(caso text, nivel text, resultado text);
CREATE TEMP TABLE ctx AS
SELECT p.id AS pub, p.socio_comercial_id AS socio, p.precio, p.moneda,
       (SELECT id FROM identidad.usuario ORDER BY id LIMIT 1) AS u1,
       (SELECT id FROM identidad.usuario ORDER BY id OFFSET 1 LIMIT 1) AS u2,
       (SELECT id FROM socio_comercial WHERE id <> p.socio_comercial_id LIMIT 1) AS otro_socio,
       gen_random_uuid() AS c_pagada, gen_random_uuid() AS c_entregada, gen_random_uuid() AS c_retenida
  FROM publicacion_comercial p ORDER BY p.id LIMIT 1;
INSERT INTO compra_a_aliado (id, publicacion_comercial_id, socio_comercial_id, comprada_por, cuenta_billetera_id, retencion_id, monto, moneda, estado, clave_idempotencia, actualizada_en)
SELECT c_pagada, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'PAGADA', 'prueba-c1', now() FROM ctx
UNION ALL SELECT c_entregada, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'ENTREGA_CONFIRMADA', 'prueba-c2', now() FROM ctx
UNION ALL SELECT c_retenida, pub, socio, u1, gen_random_uuid(), gen_random_uuid(), precio, moneda, 'RETENIDA', 'prueba-c3', now() FROM ctx;

CREATE OR REPLACE FUNCTION pg_temp.probar(caso text, nivel text, sentencia text, espera text) RETURNS void AS $$
BEGIN
  BEGIN
    EXECUTE sentencia;
    INSERT INTO r VALUES (caso, nivel, CASE WHEN espera = 'ok' THEN 'PASS (insertó)' ELSE 'FAIL: se esperaba rechazo ' || espera END);
  EXCEPTION WHEN OTHERS THEN
    INSERT INTO r VALUES (caso, nivel, CASE WHEN espera <> 'ok' AND SQLERRM LIKE '%' || espera || '%' THEN 'PASS rechazo: ' || left(SQLERRM, 90) ELSE 'FAIL: ' || left(SQLERRM, 90) END);
  END;
END $$ LANGUAGE plpgsql;

SELECT pg_temp.probar('reseña de quien compró, compra PAGADA', 'correcto', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, texto, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,5,4,'Llegó bien','PUBLICADA','r1',now())$q$, c_pagada, pub, socio, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('reseña con compra ENTREGA_CONFIRMADA y estrellas 1/1', 'límite', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,1,1,'PUBLICADA','r2',now())$q$, c_entregada, pub, socio, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('segunda reseña de la misma compra', 'límite', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,3,3,'PUBLICADA','r3',now())$q$, c_pagada, pub, socio, u1), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('estrellas 6', 'inválido', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,6,3,'PUBLICADA','r4',now())$q$, c_pagada, pub, socio, u1), 'ck_resena_compra_estrellas_producto') FROM ctx;
SELECT pg_temp.probar('estrellas 0 al socio', 'inválido', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,3,0,'PUBLICADA','r5',now())$q$, c_pagada, pub, socio, u1), 'ck_resena_compra_estrellas_socio') FROM ctx;
SELECT pg_temp.probar('reseña de compra RETENIDA (sin entrega)', 'inválido', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,4,4,'PUBLICADA','r6',now())$q$, c_retenida, pub, socio, u1), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña de otra persona sobre compra ajena', 'inválido', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,4,4,'PUBLICADA','r7',now())$q$, c_entregada, pub, socio, u2), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('reseña que cambia el socio de la compra', 'inválido', format($q$INSERT INTO resena_compra (compra_a_aliado_id, publicacion_comercial_id, socio_comercial_id, escrita_por, estrellas_producto, estrellas_socio, estado_moderacion, clave_idempotencia, actualizada_en) VALUES (%L,%L,%L,%L,4,4,'PUBLICADA','r8',now())$q$, c_retenida, pub, otro_socio, u1), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('UPDATE que cambia el autor', 'inválido', format($q$UPDATE resena_compra SET escrita_por = %L WHERE clave_idempotencia = 'r1'$q$, u2), 'R-PUB-10') FROM ctx;
SELECT pg_temp.probar('respuesta del socio sin quién ni cuándo', 'inválido', $q$UPDATE resena_compra SET respuesta_socio = 'Gracias' WHERE clave_idempotencia = 'r1'$q$, 'ck_resena_compra_respuesta');
SELECT pg_temp.probar('respuesta del socio completa', 'correcto', format($q$UPDATE resena_compra SET respuesta_socio = 'Gracias', respondida_por = %L, respondida_en = now(), actualizada_en = now() WHERE clave_idempotencia = 'r1'$q$, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('denuncia de una reseña', 'correcto', format($q$INSERT INTO denuncia_resena (resena_compra_id, denunciada_por, motivo, estado) SELECT id, %L, 'SPAM', 'ABIERTA' FROM resena_compra WHERE clave_idempotencia = 'r1'$q$, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('misma persona denuncia dos veces', 'límite', format($q$INSERT INTO denuncia_resena (resena_compra_id, denunciada_por, motivo, estado) SELECT id, %L, 'FALSA', 'ABIERTA' FROM resena_compra WHERE clave_idempotencia = 'r1'$q$, u2), 'uq_denuncia_resena_denunciante') FROM ctx;
SELECT pg_temp.probar('denuncia con motivo fuera del catálogo', 'inválido', format($q$INSERT INTO denuncia_resena (resena_compra_id, denunciada_por, motivo, estado) SELECT id, %L, 'ME_CAE_MAL', 'ABIERTA' FROM resena_compra WHERE clave_idempotencia = 'r2'$q$, u2), 'ck_denuncia_resena_motivo') FROM ctx;
SELECT pg_temp.probar('sugerencia de cliente con compra entregada', 'correcto', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'PRODUCTO',5,'Traigan café de Caranavi','RECIBIDA','s1')$q$, socio, c_pagada, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('sugerencia con la misma clave', 'límite', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'MEJORA',1,'otra','RECIBIDA','s1')$q$, socio, c_entregada, u1), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('sugerencia de quien no compró', 'inválido', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'PRODUCTO',4,'x','RECIBIDA','s2')$q$, socio, c_pagada, u2), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia con compra RETENIDA', 'inválido', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'PRODUCTO',4,'x','RECIBIDA','s3')$q$, socio, c_retenida, u1), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia a otro socio', 'inválido', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'PRODUCTO',4,'x','RECIBIDA','s4')$q$, otro_socio, c_pagada, u1), 'R-PUB-11') FROM ctx;
SELECT pg_temp.probar('sugerencia con 0 estrellas', 'inválido', format($q$INSERT INTO sugerencia_socio (socio_comercial_id, compra_a_aliado_id, sugerida_por, tipo, estrellas, texto, estado, clave_idempotencia) VALUES (%L,%L,%L,'PRODUCTO',0,'x','RECIBIDA','s5')$q$, socio, c_pagada, u1), 'ck_sugerencia_socio_estrellas') FROM ctx;
SELECT pg_temp.probar('categoría con código en minúsculas', 'inválido', $q$INSERT INTO categoria_comercial (codigo, nombre, orden, icono_clave, activa) VALUES ('cafe','Café',150,'cafe',true)$q$, 'ck_categoria_comercial_codigo');
SELECT pg_temp.probar('publicación con categoría inexistente', 'inválido', $q$UPDATE publicacion_comercial SET categoria_id = gen_random_uuid() WHERE id = (SELECT pub FROM ctx)$q$, 'foreign key');
SELECT pg_temp.probar('publicación con categoría ALMACEN', 'correcto', $q$UPDATE publicacion_comercial SET categoria_id = (SELECT id FROM categoria_comercial WHERE codigo = 'ALMACEN') WHERE id = (SELECT pub FROM ctx)$q$, 'ok');
SELECT caso, nivel, resultado FROM r;
SELECT count(*) FILTER (WHERE resultado LIKE 'PASS%') AS pass, count(*) FILTER (WHERE resultado LIKE 'FAIL%') AS fail FROM r;
SELECT publicidad.normalizar_busqueda('Café de CARANAVÍ') AS normalizado;
SET LOCAL enable_seqscan = off;
EXPLAIN (COSTS OFF) SELECT id FROM pieza_creativa WHERE publicidad.normalizar_busqueda(titulo || ' ' || coalesce(texto, '')) LIKE '%' || publicidad.normalizar_busqueda('cafe') || '%';
ROLLBACK;
