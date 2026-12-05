-- H3.S0.M4 · invariantes R-CHT-01..05 contra PostgreSQL 16 real, en tres niveles (correcto, límite, inválido).
-- Datos SINTÉTICOS (usuarios «Prueba Uno/Dos», teléfonos +5917000000x ficticios); todo dentro de BEGIN … ROLLBACK.
\set ON_ERROR_STOP on
\pset footer off
BEGIN;
SET search_path TO conversaciones, identidad, public;
CREATE TEMP TABLE r(caso text, nivel text, resultado text);
CREATE TEMP TABLE ctx AS SELECT gen_random_uuid() AS u1, gen_random_uuid() AS u2, gen_random_uuid() AS socio,
       gen_random_uuid() AS conv, gen_random_uuid() AS conv2, gen_random_uuid() AS m1, gen_random_uuid() AS m2,
       gen_random_uuid() AS adj, gen_random_uuid() AS adj2;
INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
SELECT u1, 'PRB-CHT-1', 'Prueba', 'Uno', '+59170000001', 'ACTIVO', 'BASICO', 'es', 'America/La_Paz', now() FROM ctx
UNION ALL SELECT u2, 'PRB-CHT-2', 'Prueba', 'Dos', '+59170000002', 'ACTIVO', 'BASICO', 'es', 'America/La_Paz', now() FROM ctx;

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
SELECT pg_temp.probar('R-CHT-02 ubicación fuera de rango (latitud 90.00001)', 'inválido', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, latitud, longitud, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,3,%L,'SOCIO',gen_random_uuid(),'UBICACION',90.00001,0,'VISIBLE',now(),now())$q$, conv, u2), 'ck_mensaje_chat_contenido') FROM ctx;
SELECT pg_temp.probar('R-CHT-02 texto vacío', 'inválido', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,3,%L,'CLIENTE',gen_random_uuid(),'TEXTO','   ','VISIBLE',now(),now())$q$, conv, u1), 'ck_mensaje_chat_contenido') FROM ctx;
SELECT pg_temp.probar('R-CHT-02 imagen con ubicación', 'inválido', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, latitud, longitud, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,3,%L,'CLIENTE',gen_random_uuid(),'IMAGEN',1,1,'VISIBLE',now(),now())$q$, conv, u1), 'ck_mensaje_chat_contenido') FROM ctx;

-- Orden e idempotencia (UNIQUE)
SELECT pg_temp.probar('misma secuencia dos veces en la conversación', 'límite', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) VALUES (%L,1,%L,'CLIENTE',gen_random_uuid(),'TEXTO','otro','VISIBLE',now(),now())$q$, conv, u1), 'duplicate key') FROM ctx;
SELECT pg_temp.probar('mismo id_cliente del mismo autor (reintento)', 'límite', format($q$INSERT INTO mensaje_chat (conversacion_id, secuencia, autor_id, lado, id_cliente, tipo, texto, estado_moderacion, retener_hasta, enviado_en) SELECT conversacion_id, 9, autor_id, lado, id_cliente, 'TEXTO', 'dup', 'VISIBLE', now(), now() FROM mensaje_chat WHERE id = %L$q$, m1), 'duplicate key') FROM ctx;

-- R-CHT-01 · contenido inmutable
SELECT pg_temp.probar('R-CHT-01 moderar (VISIBLE → EN_REVISION)', 'correcto', format($q$UPDATE mensaje_chat SET estado_moderacion = 'EN_REVISION' WHERE id = %L$q$, m1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 borrar para todos una vez', 'correcto', format($q$UPDATE mensaje_chat SET borrado_para_todos_en = now() WHERE id = %L$q$, m2), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 borrar para todos dos veces', 'límite', format($q$UPDATE mensaje_chat SET borrado_para_todos_en = now() + interval '1 minute' WHERE id = %L$q$, m2), 'R-CHT-01') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 editar el texto', 'inválido', format($q$UPDATE mensaje_chat SET texto = 'editado' WHERE id = %L$q$, m1), 'R-CHT-01') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 cambiar el autor', 'inválido', format($q$UPDATE mensaje_chat SET autor_id = %L WHERE id = %L$q$, u2, m1), 'R-CHT-01') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga parcial (deja ubicación)', 'inválido', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), etiqueta_ubicacion = NULL WHERE id = %L$q$, m2), 'R-CHT-01') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 purga completa por retención', 'correcto', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now(), texto = NULL WHERE id = %L$q$, m1), 'ok') FROM ctx;
SELECT pg_temp.probar('R-CHT-01 segunda purga', 'límite', format($q$UPDATE mensaje_chat SET contenido_purgado_en = now() + interval '1 day' WHERE id = %L$q$, m1), 'R-CHT-01') FROM ctx;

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
SELECT pg_temp.probar('carpeta del socio', 'correcto', format($q$INSERT INTO carpeta_chat (socio_comercial_id, nombre, orden, activa, creada_por) VALUES (%L,'Pedidos',0,true,%L)$q$, socio, u2), 'ok') FROM ctx;
SELECT pg_temp.probar('carpeta con el mismo nombre en el socio', 'límite', format($q$INSERT INTO carpeta_chat (socio_comercial_id, nombre, orden, activa, creada_por) VALUES (%L,'Pedidos',1,true,%L)$q$, socio, u2), 'duplicate key') FROM ctx;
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
