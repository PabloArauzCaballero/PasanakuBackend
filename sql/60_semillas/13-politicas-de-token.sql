-- Parámetros de emisión y validación de tokens, uno por propósito. Sin la fila, el propósito no puede emitir token: el vencimiento, el largo del código y el tope de intentos son dato, no constante en el código.
-- GENERADO desde infra/seeders/minimos/13-politicas-de-token.json — no editar a mano.

-- OTP de seis digitos para confirmar el correo durante el alta mediante Gmail API.
INSERT INTO politica_token (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde) VALUES
  ('VERIFICACION_CORREO', 600, 6, 5, 2, 60, 5, 'CORREO', FALSE, TRUE, '2026-10-07T00:00:00-04:00')
ON CONFLICT (proposito, vigente_desde) DO NOTHING;

-- OTP numéricos: código corto, vida corta y pocos intentos. La ventana de 5 minutos y los 3 intentos son el estándar de segundo factor en banca móvil.
INSERT INTO politica_token (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde) VALUES
  ('SEGUNDO_FACTOR', 300, 6, 3, 3, 60, 10, 'SMS,WHATSAPP,APP_AUTENTICADORA', FALSE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('INICIO_SESION_SIN_CONTRASENA', 300, 6, 3, 3, 60, 10, 'SMS,WHATSAPP', FALSE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('VERIFICACION_TELEFONO', 600, 6, 5, 3, 60, 8, 'SMS,WHATSAPP,LLAMADA_VOZ', FALSE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('RECUPERACION_CONTRASENA', 900, 8, 3, 2, 120, 5, 'SMS,CORREO', FALSE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('CAMBIO_TELEFONO', 300, 6, 3, 2, 120, 3, 'CORREO', TRUE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('CAMBIO_CORREO', 300, 6, 3, 2, 120, 3, 'SMS,WHATSAPP', TRUE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('AUTORIZACION_DISPOSITIVO', 300, 6, 3, 2, 120, 5, 'SMS,WHATSAPP,CORREO', FALSE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('CONFIRMACION_ENTREGA', 3600, 6, 3, 2, 60, 5, 'SMS,WHATSAPP,PUSH_APP', TRUE, TRUE, '2026-01-01T00:00:00-04:00')
ON CONFLICT (proposito, vigente_desde) DO NOTHING;

-- Enlaces firmados: no son adivinables, así que la vida es más larga, pero `longitud_codigo` es la del secreto aleatorio y no un código que alguien tipea.
INSERT INTO politica_token (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde) VALUES
  ('VERIFICACION_CORREO', 86400, 32, 5, 2, 300, 5, 'CORREO', FALSE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('INVITACION_GRUPO', 604800, 32, 5, 2, 300, 20, 'SMS,WHATSAPP,CORREO', FALSE, FALSE, '2026-01-01T00:00:00-04:00'),
  ('INVITACION_GRUPO', 604800, 32, 5, 2, 300, 20, 'ENLACE,SMS,WHATSAPP,CORREO', FALSE, FALSE, '2026-10-11T00:00:00-04:00'),
  ('ENLACE_PAGO', 172800, 32, 10, 3, 120, 20, 'SMS,WHATSAPP,PUSH_APP', FALSE, FALSE, '2026-01-01T00:00:00-04:00'),
  ('FIRMA_REGLAMENTO', 259200, 32, 5, 2, 300, 5, 'WHATSAPP,CORREO,PUSH_APP', FALSE, TRUE, '2026-01-01T00:00:00-04:00'),
  ('EXPORTACION_DATOS', 604800, 32, 3, 1, 600, 2, 'CORREO', TRUE, TRUE, '2026-01-01T00:00:00-04:00')
ON CONFLICT (proposito, vigente_desde) DO NOTHING;

-- Refresh de sesión del backoffice (ADR-010): viaja en cookie httpOnly + Secure + SameSite estricto, se rota en cada uso y su reuso revoca la familia (trigger R-SEG-09). Vive lo mismo que la sesión (aportaya.acceso.vigencia-sesion, 12 h). Cada uso emite uno nuevo, por eso el tope diario es alto.
INSERT INTO politica_token (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde) VALUES
  ('REFRESCO_SESION', 43200, 64, 1, 0, 0, 200, 'COOKIE_HTTPONLY', FALSE, FALSE, '2026-01-01T00:00:00-04:00')
ON CONFLICT (proposito, vigente_desde) DO NOTHING;

-- Firma de contratos dentro de la app con sesión autenticada (clic de aceptación): el token no viaja a ningún buzón, queda como evidencia de quién aceptó qué texto y cuándo. Lo usa el contrato de organizador Aprendiz (CU-90 vía básica).
INSERT INTO politica_token (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde) VALUES
  ('FIRMA_CONTRATO', 900, 32, 1, 5, 0, 10, 'APP', FALSE, FALSE, '2026-10-17T00:00:00-04:00')
ON CONFLICT (proposito, vigente_desde) DO NOTHING;

-- Primer acceso y recuperación asistida del operador del backoffice (P-1, P-4, ADR-038): enlace de un solo uso al correo institucional, solo su hash con pepper queda en la base. La invitación vive 72 h y la recuperación 24 h una vez cumplido el enfriamiento; ambos plazos son parámetro a confirmar con el responsable de seguridad. MKT Ola 2 (CU-145): INVITACION_SOCIO copia la política de INVITACION_OPERADOR (72 h, un uso, solo CORREO) para las credenciales del socio en apps/portal-socios; mismo parámetro a confirmar con seguridad.
INSERT INTO politica_token (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde) VALUES
  ('INVITACION_OPERADOR', 259200, 32, 5, 0, 300, 5, 'CORREO', FALSE, TRUE, '2026-11-24T00:00:00-04:00'),
  ('RECUPERACION_OPERADOR_CLAVE', 86400, 32, 5, 0, 300, 5, 'CORREO', FALSE, TRUE, '2026-11-24T00:00:00-04:00'),
  ('REINSCRIPCION_FACTOR', 86400, 32, 5, 0, 300, 5, 'CORREO', FALSE, TRUE, '2026-11-24T00:00:00-04:00'),
  ('INVITACION_SOCIO', 259200, 32, 5, 0, 300, 5, 'CORREO', FALSE, TRUE, '2026-12-05T00:00:00-04:00')
ON CONFLICT (proposito, vigente_desde) DO NOTHING;

-- CU-194 (ADR-092): permiso para activar el primer autenticador desde el ingreso, después de comprobar la clave y un código del correo. Diez minutos, un solo uso, opaco. NIST SP 800-63B-4 limita a 10 minutos y a un uso los códigos para vincular un autenticador; el plazo es parámetro a confirmar con seguridad.
INSERT INTO politica_token (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora, cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido, invalida_anteriores, vigente_desde) VALUES
  ('ENROLAMIENTO_FACTOR', 600, 32, 5, 0, 0, 20, 'RESPUESTA_HTTPS', FALSE, TRUE, '2026-12-25T00:00:00-04:00')
ON CONFLICT (proposito, vigente_desde) DO NOTHING;
