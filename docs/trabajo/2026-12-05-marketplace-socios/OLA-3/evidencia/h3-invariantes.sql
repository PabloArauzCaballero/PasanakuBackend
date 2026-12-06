-- H3.S0.M4 · invariantes R-CHT-01..05 contra PostgreSQL 16 real, en tres niveles (correcto, límite, inválido).
-- R0 (H3.S6.M5/M6/M8): + retención y denuncia en la purga (R-CHT-01), carpeta del mismo socio (R-CHT-06) y
-- boleto de un uso con vigencia ≤ 5 min (R-CHT-07).
-- Datos SINTÉTICOS (usuarios «Prueba Uno/Dos», teléfonos +5917009990x ficticios: los +5917000000x ya los usan semillas de dev); todo dentro de BEGIN … ROLLBACK.
\set ON_ERROR_STOP on
\pset footer off
BEGIN;
SET search_path TO conversaciones, identidad, public;
CREATE TEMP TABLE r(caso text, nivel text, resultado text);
CREATE TEMP TABLE ctx AS SELECT gen_random_uuid() AS u1, gen_random_uuid() AS u2, gen_random_uuid() AS socio,
       gen_random_uuid() AS conv, gen_random_uuid() AS conv2, gen_random_uuid() AS m1, gen_random_uuid() AS m2,
       gen_random_uuid() AS adj, gen_random_uuid() AS adj2,
       gen_random_uuid() AS m3, gen_random_uuid() AS m4, gen_random_uuid() AS m5, gen_random_uuid() AS m6,
       gen_random_uuid() AS socio2, gen_random_uuid() AS carp_a, gen_random_uuid() AS carp_b,
       gen_random_uuid() AS conv3, gen_random_uuid() AS b1, gen_random_uuid() AS b2, gen_random_uuid() AS b3, gen_random_uuid() AS b4;
INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
SELECT u1, 'PRB-CHT-1', 'Prueba', 'Uno', '+59170099901', 'ACTIVO', 'BASICO', 'es', 'America/La_Paz', now() FROM ctx
UNION ALL SELECT u2, 'PRB-CHT-2', 'Prueba', 'Dos', '+59170099902', 'ACTIVO', 'BASICO', 'es', 'America/La_Paz', now() FROM ctx;

CREATE OR REPLACE FUNCTION pg_temp.probar(caso text, nivel text, sentencia text, espera text) RETURNS void AS $$
BEGIN
  BEGIN
    EXECUTE sentencia;
    INSERT INTO r VALUES (caso, nivel, CASE WHEN espera = 'ok' THEN 'PASS (aceptó)' ELSE 'FAIL: se esperaba rechazo ' || espera END);
  EXCEPTION WHEN OTHERS THEN
    INSERT INTO r VALUES (caso, nivel, CASE WHEN espera <> 'ok' AND SQLERRM LIKE '%' || espera || '%' THEN 'PASS rechazo: ' || left(SQLERRM, 80) ELSE 'FAIL: ' || left(SQLERRM, 80) END);
  END;
END $$ LANGUAGE plpgsql;

-- Conversación
SELECT pg_temp.probar('iniciar conversación cliente↔socio', 'correcto', format($q$INSERT INTO conversacion (id, cliente_id, socio_comercial_id, nombre_socio, estado, ultima_secuencia, ultima_version) VALUES (%L,%L,%L,'Socio sintético','ACTIVA',0,0)$q$, conv, u1, socio), 'ok') FROM ctx;
SELECT pg_temp.probar('segunda conversación del mismo par (cliente, socio)', 'límite', format($q$INSERT INTO conversacion (id, cliente_id, socio_comercial_id, nombre_socio, estado, ultima_secuencia, ultima_version) VALUES (%L,%L,%L,'Socio sintético','ACTIVA',0,0)$q$, conv2, u1, socio), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('estado fuera de la lista', 'inválido', format($q$INSERT INTO conversacion (id, cliente_id, socio_comercial_id, nombre_socio, estado, ultima_secuencia, ultima_version) VALUES (%L,%L,%L,'X','ABIERTA',0,0)$q$, conv2, u2, socio), 'ck_conversacion_estado') FROM ctx;

-- R-CHT-02 · contenido coherente con el tipo
SELECT pg_temp.probar('R-CHT-02 texto con texto', 'correcto', format($q$INSERT INTO mensaje_chat (id, conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,%L,1,%L,'CLIENTE',gen_random_uuid(),'TEXTO','Hola, ¿tienen talla 40?','VISIBLE',now()+interval '730 days',now())$q$, m1, conv, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-02 ubicación en el borde (-90, 180)', 'límite', format($q$INSERT INTO mensaje_chat (id, conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, latitud, longitud, etiqueta_ubicacion, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,%L,2,%L,'SOCIO',gen_random_uuid(),'UBICACION',-90.00000,180.00000,'Tienda','VISIBLE',now()+interval '730 days',now())$q$, m2, conv, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-02 ubicación fuera de rango (latitud 90.00001)', 'inválido', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, latitud, longitud, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,3,%L,'SOCIO',gen_random_uuid(),'UBICACION',90.00001,0,'VISIBLE',now()+interval '730 days',now())$q$, conv, u2), 'ck_mensaje_chat_contenido') FROM ctx;
SELECT pg_temp.probar('R-CHT-02 texto vacío', 'inválido', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,3,%L,'CLIENTE',gen_random_uuid(),'TEXTO','   ','VISIBLE',now()+interval '730 days',now())$q$, conv, u1), 'ck_mensaje_chat_contenido') FROM ctx;
SELECT pg_temp.probar('R-CHT-02 imagen con ubicación', 'inválido', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, latitud, longitud, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,3,%L,'CLIENTE',gen_random_uuid(),'IMAGEN',1,1,'VISIBLE',now()+interval '730 days',now())$q$, conv, u1), 'ck_mensaje_chat_contenido') FROM ctx;

-- Orden e idempotencia (UNIQUE)
SELECT pg_temp.probar('misma secuencia dos veces en la conversación', 'límite', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,1,%L,'CLIENTE',gen_random_uuid(),'TEXTO','otro','VISIBLE',now()+interval '730 days',now())$q$, conv, u1), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('mismo id_cliente del mismo autor (reintento)', 'límite', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) SELECT conversacion_id, 9, autor_id, lado, id_cliente, 'TEXTO', 'dup', 'VISIBLE', now()+interval '730 days', now() FROM mensaje_chat WHERE id = %L$q$, m1), 'duplicate key') FROM ctx;

-- R-CHT-01 · contenido inmutable
SELECT pg_temp.probar('R-CHT-01 moderar (VISIBLE → EN_REVISION)', 'correcto', format($q$UPDATE mensaje_chat SET estado_moderacion = 'EN_REVISION' WHERE id = %L$q$, m1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 borrar para todos una vez', 'correcto', format($q$UPDATE mensaje_chat SET borrado_para_todos_en = now() WHERE id = %L$q$, m2), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 borrar para todos dos veces', 'límite', format($q$UPDATE mensaje_chat SET borrado_para_todos_en = now() + interval '1 minute' WHERE id = %L$q$, m2), 'R-CHT-01') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 editar el texto', 'inválido', format($q$UPDATE mensaje_chat SET texto = 'editado' WHERE id = %L$q$, m1), 'R-CHT-01') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 cambiar el autor', 'inválido', format($q$UPDATE mensaje_chat SET autor_id = %L WHERE id = %L$q$, u2, m1), 'R-CHT-01') FROM ctx;
-- R-CHT-01 · purga por retención (H-5): sólo con retener_hasta vencido y sin denuncia ABIERTA.
-- now() es fijo dentro de la transacción: «en el instante exacto» es retener_hasta = now().
SELECT pg_temp.probar('R-CHT-01 mensaje vencido hace 1 día (ubicación)', 'correcto', format($q$INSERT INTO mensaje_chat (id, conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, latitud, longitud, etiqueta_ubicacion, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,%L,4,%L,'SOCIO',gen_random_uuid(),'UBICACION',-16.50000,-68.15000,'Tienda','VISIBLE',now()-interval '1 day',now()-interval '731 days')$q$, m4, conv, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 mensaje que vence justo ahora', 'correcto', format($q$INSERT INTO mensaje_chat (id, conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,%L,3,%L,'CLIENTE',gen_random_uuid(),'TEXTO','viejo','VISIBLE',now(),now()-interval '730 days')$q$, m3, conv, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 mensaje que vence en 1 s', 'correcto', format($q$INSERT INTO mensaje_chat (id, conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,%L,5,%L,'CLIENTE',gen_random_uuid(),'TEXTO','casi','VISIBLE',now()+interval '1 second',now()-interval '730 days')$q$, m5, conv, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 mensaje vencido con denuncia', 'correcto', format($q$INSERT INTO mensaje_chat (id, conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,%L,6,%L,'CLIENTE',gen_random_uuid(),'TEXTO','denunciado','VISIBLE',now()-interval '1 day',now()-interval '731 days')$q$, m6, conv, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 retener_hasta anterior al envío', 'inválido', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,7,%L,'CLIENTE',gen_random_uuid(),'TEXTO','x','VISIBLE',now()-interval '1 day',now())$q$, conv, u1), 'ck_mensaje_chat_retencion') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 retener_hasta igual al envío', 'límite', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,7,%L,'CLIENTE',gen_random_uuid(),'TEXTO','x','VISIBLE',now(),now())$q$, conv, u1), 'ck_mensaje_chat_retencion') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga parcial (deja ubicación)', 'inválido', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), etiqueta_ubicacion = NULL WHERE id = %L$q$, m4), 'vacia todo el contenido') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga completa por retención vencida', 'correcto', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), latitud = NULL, longitud = NULL, etiqueta_ubicacion = NULL WHERE id = %L$q$, m4), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga en el instante exacto de retener_hasta', 'límite', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), texto = NULL WHERE id = %L$q$, m3), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga 1 s antes de retener_hasta', 'límite', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), texto = NULL WHERE id = %L$q$, m5), 'se conserva hasta') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga de un mensaje con 730 días por delante', 'inválido', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), texto = NULL WHERE id = %L$q$, m1), 'se conserva hasta') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 segunda purga', 'límite', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now() + interval '1 day' WHERE id = %L$q$, m4), 'ya fue purgado') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 denuncia ABIERTA sobre el mensaje vencido', 'correcto', format($q$INSERT INTO denuncia_mensaje (mensaje_chat_id, denunciada_por, motivo, estado) VALUES (%L,%L,'FRAUDE','ABIERTA')$q$, m6, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga con denuncia ABIERTA', 'inválido', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), texto = NULL WHERE id = %L$q$, m6), 'denuncia abierta') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 la denuncia se resuelve (PROCEDENTE)', 'correcto', format($q$UPDATE denuncia_mensaje SET estado = 'PROCEDENTE', resuelta_por = %L, resuelta_en = now() WHERE mensaje_chat_id = %L$q$, u1, m6), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga con la denuncia ya resuelta', 'correcto', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), texto = NULL WHERE id = %L$q$, m6), 'ok') FROM ctx;

SELECT pg_temp.probar('R-CHT-01 (R1 N-1) denuncia sobre un mensaje ya purgado', 'inválido', format($q$INSERT INTO denuncia_mensaje (mensaje_chat_id, denunciada_por, motivo, estado) VALUES (%L,%L,'FRAUDE','ABIERTA')$q$, m4, u1), 'ya fue purgado y no admite denuncia') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 (R1 N-1) denuncia sobre un mensaje todavía sin purgar', 'correcto', format($q$INSERT INTO denuncia_mensaje (mensaje_chat_id, denunciada_por, motivo, estado) VALUES (%L,%L,'SPAM','ABIERTA')$q$, m5, u2), 'ok') FROM ctx;
-- R-CHT-01 (R2 H-1) · la denuncia no se reabre ni se mueve de mensaje por UPDATE (la purga confia en que una ABIERTA solo nace por INSERT).
SELECT pg_temp.probar('R-CHT-01 (R2 H-1) editar el detalle de una denuncia ABIERTA', 'límite', format($q$UPDATE denuncia_mensaje SET detalle = 'ampliado' WHERE mensaje_chat_id = %L AND denunciada_por = %L$q$, m5, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 (R2 H-1) reabrir una denuncia PROCEDENTE', 'inválido', format($q$UPDATE denuncia_mensaje SET estado = 'ABIERTA', resuelta_por = NULL, resuelta_en = NULL WHERE mensaje_chat_id = %L$q$, m6), 'no se reabre') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 (R2 H-1) cambiar una denuncia resuelta de PROCEDENTE a IMPROCEDENTE', 'inválido', format($q$UPDATE denuncia_mensaje SET estado = 'IMPROCEDENTE' WHERE mensaje_chat_id = %L$q$, m6), 'no se reabre') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 (R2 H-1) mover una denuncia ABIERTA a un mensaje purgado', 'inválido', format($q$UPDATE denuncia_mensaje SET mensaje_chat_id = %L WHERE mensaje_chat_id = %L AND denunciada_por = %L$q$, m4, m5, u2), 'no cambia de mensaje') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 (R2 H-1) cambiar el denunciante', 'inválido', format($q$UPDATE denuncia_mensaje SET denunciada_por = %L WHERE mensaje_chat_id = %L AND denunciada_por = %L$q$, u1, m5, u2), 'no cambia de mensaje') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 (R2 H-1) cambiar el motivo', 'inválido', format($q$UPDATE denuncia_mensaje SET motivo = 'ACOSO' WHERE mensaje_chat_id = %L AND denunciada_por = %L$q$, m5, u2), 'no cambia de mensaje') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 (R2 H-1) resolver una denuncia ABIERTA (IMPROCEDENTE)', 'correcto', format($q$UPDATE denuncia_mensaje SET estado = 'IMPROCEDENTE', resuelta_por = %L, resuelta_en = now() WHERE mensaje_chat_id = %L AND denunciada_por = %L$q$, u1, m5, u2), 'ok') FROM ctx;

-- R-CHT-03 · feed append-only con versión única
SELECT pg_temp.probar('R-CHT-03 evento versión 1', 'correcto', format($q$INSERT INTO evento_conversacion (conversacion_id, version, tipo, mensaje_chat_id, datos, ocurrido_en) VALUES (%L,1,'MENSAJE_NUEVO',%L,'{}',now())$q$, conv, m1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-03 versión repetida', 'límite', format($q$INSERT INTO evento_conversacion (conversacion_id, version, tipo, datos, ocurrido_en) VALUES (%L,1,'VISTO','{}',now())$q$, conv), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('R-CHT-03 UPDATE del feed', 'inválido', format($q$UPDATE evento_conversacion SET tipo = 'VISTO' WHERE conversacion_id = %L$q$, conv), 'append') FROM ctx;
SELECT pg_temp.probar('R-CHT-03 DELETE del feed', 'inválido', format($q$DELETE FROM evento_conversacion WHERE conversacion_id = %L$q$, conv), 'append') FROM ctx;

-- R-CHT-04 · contadores monótonos
SELECT pg_temp.probar('R-CHT-04 avanzar contadores', 'correcto', format($q$UPDATE conversacion SET ultima_secuencia = 2, ultima_version = 1 WHERE id = %L$q$, conv), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-04 mismo valor (idempotente)', 'límite', format($q$UPDATE conversacion SET ultima_secuencia = 2 WHERE id = %L$q$, conv), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-04 retroceder la secuencia', 'inválido', format($q$UPDATE conversacion SET ultima_secuencia = 1 WHERE id = %L$q$, conv), 'R-CHT-04') FROM ctx;
SELECT pg_temp.probar('R-CHT-04 cambiar de socio', 'inválido', format($q$UPDATE conversacion SET socio_comercial_id = gen_random_uuid() WHERE id = %L$q$, conv), 'R-CHT-04') FROM ctx;
SELECT pg_temp.probar('R-CHT-04 participante lee hasta 2', 'correcto', format($q$INSERT INTO participante_conversacion (conversacion_id, usuario_id, lado, visto_desactivado, ultima_secuencia_entregada, ultima_secuencia_leida, actualizado_en) VALUES (%L,%L,'CLIENTE',false,2,2,now())$q$, conv, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-04 lectura retrocede', 'inválido', format($q$UPDATE participante_conversacion SET ultima_secuencia_leida = 1 WHERE conversacion_id = %L AND usuario_id = %L$q$, conv, u1), 'R-CHT-04') FROM ctx;

-- R-CHT-05 · adjunto atado a un único mensaje del mismo autor y conversación
SELECT pg_temp.probar('R-CHT-05 adjunto pendiente', 'correcto', format($q$INSERT INTO adjunto_chat (id, conversacion_id, subido_por, clave_objeto, tipo_detectado, bytes, hash_archivo, estado) VALUES (%L,%L,%L,'s3://conversaciones/x/a.jpg','image/jpeg',1024,repeat('a',64),'PENDIENTE')$q$, adj, conv, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-05 atar al mensaje de OTRO autor', 'inválido', format($q$UPDATE adjunto_chat SET mensaje_chat_id = %L, estado = 'ADJUNTO' WHERE id = %L$q$, m1, adj), 'R-CHT-05') FROM ctx;
SELECT pg_temp.probar('R-CHT-05 atar al mensaje propio', 'correcto', format($q$UPDATE adjunto_chat SET mensaje_chat_id = %L, estado = 'ADJUNTO' WHERE id = %L$q$, m2, adj), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-05 re-atar a otro mensaje', 'límite', format($q$UPDATE adjunto_chat SET mensaje_chat_id = %L WHERE id = %L$q$, m1, adj), 'R-CHT-05') FROM ctx;
SELECT pg_temp.probar('R-CHT-05 bytes = 0', 'inválido', format($q$INSERT INTO adjunto_chat (id, conversacion_id, subido_por, clave_objeto, tipo_detectado, bytes, hash_archivo, estado) VALUES (%L,%L,%L,'s3://x','image/png',0,repeat('b',64),'PENDIENTE')$q$, adj2, conv, u1), 'ck_adjunto_chat_bytes') FROM ctx;

-- Reacciones, denuncias, carpetas, boletos (UNIQUE)
SELECT pg_temp.probar('reacción de u2', 'correcto', format($q$INSERT INTO reaccion_chat (mensaje_chat_id, usuario_id, reaccion) VALUES (%L,%L,'ME_GUSTA')$q$, m1, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('segunda reacción de u2 al mismo mensaje', 'límite', format($q$INSERT INTO reaccion_chat (mensaje_chat_id, usuario_id, reaccion) VALUES (%L,%L,'GRACIAS')$q$, m1, u2), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('reacción fuera de la lista', 'inválido', format($q$INSERT INTO reaccion_chat (mensaje_chat_id, usuario_id, reaccion) VALUES (%L,%L,'FUEGO')$q$, m2, u1), 'ck_reaccion_chat_reaccion') FROM ctx;
SELECT pg_temp.probar('denuncia de u2', 'correcto', format($q$INSERT INTO denuncia_mensaje (mensaje_chat_id, denunciada_por, motivo, estado) VALUES (%L,%L,'ACOSO','ABIERTA')$q$, m1, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('segunda denuncia del mismo mensaje por u2', 'límite', format($q$INSERT INTO denuncia_mensaje (mensaje_chat_id, denunciada_por, motivo, estado) VALUES (%L,%L,'SPAM','ABIERTA')$q$, m1, u2), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('carpeta del socio', 'correcto', format($q$INSERT INTO carpeta_chat (id, socio_comercial_id, nombre, orden, activa, creada_por) VALUES (%L,%L,'Pedidos',0,true,%L)$q$, carp_a, socio, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('carpeta con el mismo nombre en el socio', 'límite', format($q$INSERT INTO carpeta_chat (socio_comercial_id, nombre, orden, activa, creada_por) VALUES (%L,'Pedidos',1,true,%L)$q$, socio, u2), 'duplicate key') FROM ctx;

-- R-CHT-06 · la conversación sólo va a una carpeta de su mismo socio (H-6)
SELECT pg_temp.probar('R-CHT-06 carpeta de OTRO socio (mismo nombre: no choca)', 'correcto', format($q$INSERT INTO carpeta_chat (id, socio_comercial_id, nombre, orden, activa, creada_por) VALUES (%L,%L,'Pedidos',0,true,%L)$q$, carp_b, socio2, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-06 mover la conversación a la carpeta de su socio', 'correcto', format($q$UPDATE conversacion SET carpeta_chat_id = %L WHERE id = %L$q$, carp_a, conv), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-06 sacarla de la carpeta (NULL)', 'límite', format($q$UPDATE conversacion SET carpeta_chat_id = NULL WHERE id = %L$q$, conv), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-06 mover la conversación a la carpeta de OTRO socio', 'inválido', format($q$UPDATE conversacion SET carpeta_chat_id = %L WHERE id = %L$q$, carp_b, conv), 'R-CHT-06') FROM ctx;
SELECT pg_temp.probar('R-CHT-06 crear una conversación ya en la carpeta de OTRO socio', 'inválido', format($q$INSERT INTO conversacion (id, cliente_id, socio_comercial_id, nombre_socio, estado, carpeta_chat_id, ultima_secuencia, ultima_version) VALUES (%L,%L,%L,'Socio sintético','ACTIVA',%L,0,0)$q$, conv3, u2, socio, carp_b), 'R-CHT-06') FROM ctx;
SELECT pg_temp.probar('R-CHT-06 pasar la carpeta a OTRO socio', 'inválido', format($q$UPDATE carpeta_chat SET socio_comercial_id = %L WHERE id = %L$q$, socio2, carp_a), 'R-CHT-06') FROM ctx;
-- R-CHT-07 · boleto de un uso con vigencia ≤ 5 min (H-8)
SELECT pg_temp.probar('R-CHT-07 boleto de 60 s', 'correcto', format($q$INSERT INTO boleto_tiempo_real (id, usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,%L,gen_random_uuid(),repeat('d',64),now(),now()+interval '60 seconds')$q$, b1, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 consumir el boleto', 'correcto', format($q$UPDATE boleto_tiempo_real SET consumido_en = now() WHERE id = %L AND consumido_en IS NULL$q$, b1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 re-armar el boleto (consumido_en = NULL)', 'inválido', format($q$UPDATE boleto_tiempo_real SET consumido_en = NULL WHERE id = %L$q$, b1), 'R-CHT-07') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 consumirlo otra vez', 'límite', format($q$UPDATE boleto_tiempo_real SET consumido_en = now() + interval '1 second' WHERE id = %L$q$, b1), 'R-CHT-07') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 vigencia de 5 min exactos', 'límite', format($q$INSERT INTO boleto_tiempo_real (id, usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,%L,gen_random_uuid(),repeat('e',64),now(),now()+interval '5 minutes')$q$, b2, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 extender la vigencia de un boleto sin usar', 'inválido', format($q$UPDATE boleto_tiempo_real SET vence_en = vence_en + interval '1 minute' WHERE id = %L$q$, b2), 'R-CHT-07') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 vigencia de 5 min y 1 s', 'límite', format($q$INSERT INTO boleto_tiempo_real (usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,gen_random_uuid(),repeat('f',64),now(),now()+interval '5 minutes 1 second')$q$, u1), 'ck_boleto_tiempo_real_vigencia') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 vigencia de 365 días', 'inválido', format($q$INSERT INTO boleto_tiempo_real (usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,gen_random_uuid(),repeat('1',64),now(),now()+interval '365 days')$q$, u1), 'ck_boleto_tiempo_real_vigencia') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 vencido al emitir', 'inválido', format($q$INSERT INTO boleto_tiempo_real (usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,gen_random_uuid(),repeat('2',64),now(),now()-interval '1 day')$q$, u1), 'ck_boleto_tiempo_real_vigencia') FROM ctx;
-- R1 N-2 · el boleto no se consume vencido ni se emite en el futuro
SELECT pg_temp.probar('R-CHT-07 (R1 N-2) emitido en now()', 'correcto', format($q$INSERT INTO boleto_tiempo_real (usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,gen_random_uuid(),repeat('3',64),now(),now()+interval '60 seconds')$q$, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 (R1 N-2) emitido en now() + 4 s (margen de reloj)', 'límite', format($q$INSERT INTO boleto_tiempo_real (usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,gen_random_uuid(),repeat('4',64),now()+interval '4 seconds',now()+interval '64 seconds')$q$, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 (R1 N-2) emitido en now() + 6 s', 'límite', format($q$INSERT INTO boleto_tiempo_real (usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,gen_random_uuid(),repeat('5',64),now()+interval '6 seconds',now()+interval '66 seconds')$q$, u1), 'fecha futura') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 (R1 N-2) emitido en now() + 365 días', 'inválido', format($q$INSERT INTO boleto_tiempo_real (usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,gen_random_uuid(),repeat('6',64),now()+interval '365 days',now()+interval '365 days 5 minutes')$q$, u1), 'fecha futura') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 (R1 N-2) boleto vencido hace 1 s, sin consumir', 'correcto', format($q$INSERT INTO boleto_tiempo_real (id, usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,%L,gen_random_uuid(),repeat('7',64),now()-interval '61 seconds',now()-interval '1 second')$q$, b3, u1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 (R1 N-2) consumir un boleto vencido', 'inválido', format($q$UPDATE boleto_tiempo_real SET consumido_en = now() WHERE id = %L AND consumido_en IS NULL$q$, b3), 'ya vencio') FROM ctx;
SELECT pg_temp.probar('R-CHT-07 (R1 N-2) consumir en el instante exacto de vence_en', 'límite', format($q$INSERT INTO boleto_tiempo_real (id, usuario_id, sesion_id, hash_boleto, emitido_en, vence_en) VALUES (%L,%L,gen_random_uuid(),repeat('8',64),now()-interval '60 seconds',now()); UPDATE boleto_tiempo_real SET consumido_en = now() WHERE id = %L$q$, b4, u1, b4), 'ok') FROM ctx;
SELECT pg_temp.probar('boleto con hash repetido', 'límite', format($q$INSERT INTO boleto_tiempo_real (usuario_id, sesion_id, hash_boleto, vence_en) VALUES (%L,gen_random_uuid(),repeat('c',64),now()+interval '60 seconds'), (%L,gen_random_uuid(),repeat('c',64),now()+interval '60 seconds')$q$, u1, u1), 'duplicate key') FROM ctx;

-- Permisos del rol del servicio (regla 98.1.1: no ve publicidad; el feed es append-only)
INSERT INTO r SELECT 'svc_conversaciones no lee publicidad.socio_comercial', 'inválido',
  CASE WHEN has_table_privilege('svc_conversaciones','publicidad.socio_comercial','SELECT') THEN 'FAIL' ELSE 'PASS' END;
INSERT INTO r SELECT 'svc_conversaciones sin UPDATE sobre evento_conversacion', 'inválido',
  CASE WHEN has_table_privilege('svc_conversaciones','conversaciones.evento_conversacion','UPDATE') THEN 'FAIL' ELSE 'PASS' END;
INSERT INTO r SELECT 'svc_conversaciones con INSERT sobre mensaje_chat', 'correcto',
  CASE WHEN has_table_privilege('svc_conversaciones','conversaciones.mensaje_chat','INSERT') THEN 'PASS' ELSE 'FAIL' END;

SELECT nivel, caso, resultado FROM r;
SELECT count(*) FILTER (WHERE resultado LIKE 'PASS%') AS pass, count(*) FILTER (WHERE resultado LIKE 'FAIL%') AS fail FROM r;
ROLLBACK;
