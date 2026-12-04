-- CORR-A H2 · las sentencias NUEVAS de entregas (las mismas que arma jOOQ en CuentaDestinoRepositorio.decidirDePrueba,
-- bitacoraDePrueba, quitar/designarPrincipal y LecturaDelBeneficiarioRepositorio.registrarLecturaDeCuenta), corridas
-- contra PostgreSQL 16 REAL armado como TEST, con el rol del servicio (svc_entregas) y el contexto de sesion que fija
-- Datos.conContexto (RLS por titular). DESVIO declarado: no reemplaza CU18VerificacionDePruebaTest (Testcontainers),
-- que no corrio porque Docker estaba caido; prueba que la base acepta lo que el codigo escribe (CHECK, grants, RLS,
-- disparadores de la bitacora). Datos SINTETICOS: usuario de seeders/dev/02, cuenta inventada para la prueba.
\set ON_ERROR_STOP on
SET search_path TO aportes, auditoria, cumplimiento, entregas, erp, garantia, grupos, identidad, inversiones, notificaciones, nucleo_financiero, organizador, publicidad, tarifas, transparencia, catalogo, comun, public;
BEGIN;
\ir ../../../../sql/61_dev/01-entorno-tecnico.sql
\ir ../../../../sql/61_dev/02-usuarios-y-billeteras.sql
SELECT id AS titular FROM usuario WHERE codigo_publico = 'USR000001' \gset
SELECT id AS otro FROM usuario WHERE codigo_publico = 'USR000002' \gset
-- Una cuenta PENDIENTE de la titular y una principal VERIFICADA anterior (para el cambio).
INSERT INTO entregas.cuenta_bancaria_beneficiario (id, usuario_id, tipo_cuenta, entidad_financiera, numero_cuenta_cifrado,
  version_llave, hash_numero_cuenta, numero_enmascarado, titular_nombre, titular_documento, moneda, es_principal,
  estado_verificacion, verificada_en, bloqueada_hasta, verificacion_ref)
VALUES ('0c0a0000-0000-4000-8000-000000000001', :'titular', 'AHORRO', 'Banco de prueba', 'enc:v1:sintetico', 1,
        repeat('a', 64), '****4821', 'Persona Sintetica', '0000000', 'BOB', true, 'VERIFICADA', now() - interval '3 days',
        now() - interval '2 days', 'fixture-sintetica'),
       ('0c0a0000-0000-4000-8000-000000000002', :'titular', 'AHORRO', 'Banco de prueba', 'enc:v1:sintetico', 1,
        repeat('b', 64), '****5555', 'Persona Sintetica', '0000000', 'BOB', false, 'PENDIENTE', NULL, NULL, NULL);
COMMIT;

-- 1 · la validacion simulada como la hace el servicio: rol svc_entregas + contexto de la titular.
BEGIN;
SET LOCAL ROLE svc_entregas;
SELECT set_config('app.usuario_id', :'titular', true), set_config('app.rol', 'PARTICIPANTE', true),
       set_config('app.traza', gen_random_uuid()::text, true) \gset
UPDATE entregas.cuenta_bancaria_beneficiario
   SET estado_verificacion = 'VERIFICADA', metodo_verificacion = 'PRUEBA', verificacion_ref = 'PRUEBA:' || gen_random_uuid(),
       verificada_en = now(), bloqueada_hasta = now() + interval '24 hours'
 WHERE id = '0c0a0000-0000-4000-8000-000000000002' AND estado_verificacion = 'PENDIENTE';
-- La segunda vez la precondicion en la escritura no deja pasar nada (idempotencia del UPDATE).
UPDATE entregas.cuenta_bancaria_beneficiario
   SET estado_verificacion = 'VERIFICADA'
 WHERE id = '0c0a0000-0000-4000-8000-000000000002' AND estado_verificacion = 'PENDIENTE';
UPDATE entregas.cuenta_bancaria_beneficiario SET es_principal = false WHERE usuario_id = :'titular' AND es_principal;
UPDATE entregas.cuenta_bancaria_beneficiario SET es_principal = true WHERE id = '0c0a0000-0000-4000-8000-000000000002';
INSERT INTO comun.bitacora_evento (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id,
  valor_anterior, valor_nuevo, campos_modificados, motivo, fecha_hora)
VALUES (gen_random_uuid(), 'cuenta_bancaria_beneficiario', '0c0a0000-0000-4000-8000-000000000002', 'CAMBIO_ESTADO',
        :'titular', 'PARTICIPANTE', 'API_PUBLICA', gen_random_uuid(), '{"estado_verificacion":"PENDIENTE"}',
        '{"estado_verificacion":"VERIFICADA"}', 'estado_verificacion',
        'CORR-A validacion SIMULADA de un ambiente de prueba', now());
-- 2 · la lectura del perfil: la principal, solo el enmascarado, y su rastro.
SELECT id, numero_enmascarado, estado_verificacion, bloqueada_hasta > now() + interval '23 hours' AS espera_guardada
  FROM entregas.cuenta_bancaria_beneficiario
 WHERE usuario_id = :'titular'
 ORDER BY es_principal DESC, verificada_en DESC NULLS LAST, id DESC LIMIT 1;
INSERT INTO comun.registro_acceso_datos (usuario_consultor_id, usuario_afectado_id, tipo_dato, operacion, justificacion,
  cantidad_registros, ip_origen, fecha_hora)
VALUES (:'titular', :'titular', 'CUENTA_BANCARIA', 'LECTURA', 'Mi cuenta de cobro en el perfil (CORR-A H2)', 1,
        cast('127.0.0.1' as inet), now());
COMMIT;

-- 3 · otra persona: la politica de fila no le deja ver ni tocar la cuenta ajena.
BEGIN;
SET LOCAL ROLE svc_entregas;
SELECT set_config('app.usuario_id', :'otro', true), set_config('app.rol', 'PARTICIPANTE', true) \gset
SELECT count(*) AS cuentas_ajenas_visibles FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = :'titular';
UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'VERIFICADA'
 WHERE id = '0c0a0000-0000-4000-8000-000000000002';
COMMIT;

-- Consultas de verificacion (regla 97.7.4), como dueno de la base.
SELECT count(*) FILTER (WHERE es_principal) AS principales_de_la_titular,
       count(*) FILTER (WHERE estado_verificacion = 'VERIFICADA' AND metodo_verificacion = 'PRUEBA') AS validadas_de_prueba
  FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = :'titular';
SELECT count(*) AS decisiones_de_operador FROM entregas.verificacion_cuenta_destino
 WHERE cuenta_destino_id = '0c0a0000-0000-4000-8000-000000000002';
SELECT count(*) AS filas_de_bitacora FROM comun.bitacora_evento WHERE entidad_id = '0c0a0000-0000-4000-8000-000000000002';
SELECT count(*) AS lecturas_registradas FROM comun.registro_acceso_datos
 WHERE usuario_consultor_id = :'titular' AND tipo_dato = 'CUENTA_BANCARIA';
SELECT count(*) AS numeros_en_claro_en_la_fila FROM entregas.cuenta_bancaria_beneficiario
 WHERE numero_enmascarado !~ '^\*{4}\d{4}$' AND usuario_id = :'titular';
