-- recuperacion_asistida · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.recuperacion_asistida (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  usuario_id                         UUID,
  estado                             VARCHAR(20) NOT NULL,
  correo_nuevo                       VARCHAR(150) NOT NULL,
  huella_identificador               VARCHAR(64) NOT NULL,
  huella_dispositivo                 VARCHAR(64),
  hash_codigo                        VARCHAR(255) NOT NULL,
  codigo_expira_en                   TIMESTAMPTZ NOT NULL,
  codigo_intentos                    SMALLINT NOT NULL,
  hash_credencial                    VARCHAR(255),
  solicitada_en                      TIMESTAMPTZ DEFAULT now() NOT NULL,
  clave_anverso                      VARCHAR(255),
  clave_reverso                      VARCHAR(255),
  clave_selfie                       VARCHAR(255),
  fotos_subidas                      SMALLINT NOT NULL,
  perdio_autenticador                BOOLEAN DEFAULT FALSE NOT NULL,
  enviada_en                         TIMESTAMPTZ,
  verificada_por                     UUID,
  verificada_en                      TIMESTAMPTZ,
  motivo_verificacion                VARCHAR(200),
  aprobada_por                       UUID,
  aprobada_en                        TIMESTAMPTZ,
  motivo_aprobacion                  VARCHAR(200),
  rechazada_por                      UUID,
  rechazada_en                       TIMESTAMPTZ,
  motivo_rechazo                     VARCHAR(200),
  espera_hasta                       TIMESTAMPTZ,
  frenada_en                         TIMESTAMPTZ,
  en_vivo_desde                      TIMESTAMPTZ,
  en_vivo_heredado                   BOOLEAN DEFAULT FALSE NOT NULL,
  escalada_en                        TIMESTAMPTZ,
  retenida_desde                     TIMESTAMPTZ,
  retenida_segundos                  INTEGER NOT NULL,
  retenida_hasta                     TIMESTAMPTZ,
  canal_reabierto_en                 TIMESTAMPTZ,
  canal_reabierto_por                UUID,
  verificada_en_vivo                 BOOLEAN DEFAULT FALSE NOT NULL,
  aprobada_en_vivo                   BOOLEAN DEFAULT FALSE NOT NULL,
  token_id                           UUID,
  emitida_en                         TIMESTAMPTZ,
  completada_en                      TIMESTAMPTZ,
  fotos_de_baja_en                   TIMESTAMPTZ,
  ip_origen                          INET NOT NULL,
  CONSTRAINT pk_recuperacion_asistida PRIMARY KEY (id),
  CONSTRAINT ck_recuperacion_asistida_estado CHECK (estado IN ('CORREO_POR_CONFIRMAR', 'FOTOS_PENDIENTES', 'EN_REVISION', 'VERIFICADA', 'APROBADA', 'RECHAZADA', 'FRENADA', 'EMITIDA', 'COMPLETADA', 'VENCIDA')),
  CONSTRAINT ck_recuperacion_asistida_codigo_intentos CHECK (codigo_intentos >= 0),
  CONSTRAINT ck_recuperacion_asistida_fotos_subidas CHECK (fotos_subidas >= 0),
  CONSTRAINT ck_recuperacion_asistida_retenida_segundos CHECK (retenida_segundos >= 0)
);

COMMENT ON TABLE identidad.recuperacion_asistida IS 'Módulo 01 — Identidad, Usuarios y Seguridad. El expediente con el que una persona que perdió el teléfono o el correo recupera su cuenta: qué correo nuevo confirmó, qué fotos mandó, quién verificó su identidad, quién lo aprobó y hasta cuándo dura la espera.';
COMMENT ON COLUMN identidad.recuperacion_asistida.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.recuperacion_asistida.usuario_id IS 'FK, NULL, IDX';
COMMENT ON COLUMN identidad.recuperacion_asistida.estado IS 'CK: CORREO_POR_CONFIRMAR|FOTOS_PENDIENTES|EN_REVISION|VERIFICADA|APROBADA|RECHAZADA|FRENADA|EMITIDA|COMPLETADA|VENCIDA';
COMMENT ON COLUMN identidad.recuperacion_asistida.correo_nuevo IS 'IDX';
COMMENT ON COLUMN identidad.recuperacion_asistida.huella_identificador IS 'IDX';
COMMENT ON COLUMN identidad.recuperacion_asistida.huella_dispositivo IS 'NULL, IDX';
COMMENT ON COLUMN identidad.recuperacion_asistida.codigo_intentos IS 'CK: >= 0';
COMMENT ON COLUMN identidad.recuperacion_asistida.hash_credencial IS 'NULL, UQ';
COMMENT ON COLUMN identidad.recuperacion_asistida.clave_anverso IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.clave_reverso IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.clave_selfie IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.fotos_subidas IS 'CK: >= 0';
COMMENT ON COLUMN identidad.recuperacion_asistida.enviada_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.verificada_por IS 'FK, NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.verificada_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.motivo_verificacion IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.aprobada_por IS 'FK, NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.aprobada_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.motivo_aprobacion IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.rechazada_por IS 'FK, NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.rechazada_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.motivo_rechazo IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.espera_hasta IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.frenada_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.en_vivo_desde IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.escalada_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.retenida_desde IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.retenida_segundos IS 'CK: >= 0';
COMMENT ON COLUMN identidad.recuperacion_asistida.retenida_hasta IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.canal_reabierto_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.canal_reabierto_por IS 'FK, NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.token_id IS 'FK, NULL, UQ';
COMMENT ON COLUMN identidad.recuperacion_asistida.emitida_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.completada_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.fotos_de_baja_en IS 'NULL';
COMMENT ON COLUMN identidad.recuperacion_asistida.ip_origen IS 'IDX';
