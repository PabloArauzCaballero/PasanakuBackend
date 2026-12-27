-- envio_de_correo · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.envio_de_correo (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  parte                              VARCHAR(20) NOT NULL,
  usuario_id                         UUID,
  huella_de_red                      VARCHAR(64),
  negocio_id                         UUID,
  reservado_en                       TIMESTAMPTZ NOT NULL,
  devuelto_en                        TIMESTAMPTZ,
  CONSTRAINT pk_envio_de_correo PRIMARY KEY (id),
  CONSTRAINT ck_envio_de_correo_parte CHECK (parte IN ('ALTA', 'RECUPERACION', 'INGRESO', 'DINERO', 'SOCIO', 'INTERNO'))
);

COMMENT ON TABLE identidad.envio_de_correo IS 'Módulo 01 — Identidad, Usuarios y Seguridad. Un lugar ocupado en el cupo de correos que identidad manda directo por la casilla compartida: el código del alta, el de recuperar la clave, el de ingreso, el que confirma una operación de dinero y las invitaciones.';
COMMENT ON COLUMN identidad.envio_de_correo.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.envio_de_correo.parte IS 'CK: ALTA|RECUPERACION|INGRESO|DINERO|SOCIO|INTERNO';
COMMENT ON COLUMN identidad.envio_de_correo.usuario_id IS 'FK, NULL, IDX';
COMMENT ON COLUMN identidad.envio_de_correo.huella_de_red IS 'NULL, IDX';
COMMENT ON COLUMN identidad.envio_de_correo.negocio_id IS 'NULL, IDX';
COMMENT ON COLUMN identidad.envio_de_correo.reservado_en IS 'IDX';
COMMENT ON COLUMN identidad.envio_de_correo.devuelto_en IS 'NULL';
