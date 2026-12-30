-- texto_de_medida_cuenta · módulo 01 — Identidad, Usuarios y Seguridad
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS identidad.texto_de_medida_cuenta (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  expediente_medida_cuenta_id        UUID NOT NULL,
  tipo                               VARCHAR(10) NOT NULL,
  relacion_con_cumplimiento          VARCHAR(12) NOT NULL,
  texto                              TEXT,
  escrito_por                        UUID NOT NULL,
  escrito_en                         TIMESTAMPTZ NOT NULL,
  revision                           VARCHAR(10),
  observacion                        VARCHAR(500),
  revisado_por                       UUID,
  revisado_en                        TIMESTAMPTZ,
  CONSTRAINT pk_texto_de_medida_cuenta PRIMARY KEY (id),
  CONSTRAINT ck_texto_de_medida_cuenta_tipo CHECK (tipo IN ('HECHOS', 'RAZONES')),
  CONSTRAINT ck_texto_de_medida_cuenta_relacion_con_cumplimiento CHECK (relacion_con_cumplimiento IN ('NINGUNA', 'TIENE', 'NO_SE_SABE')),
  CONSTRAINT ck_texto_de_medida_cuenta_revision CHECK (revision IN ('APROBADO', 'DEVUELTO'))
);

COMMENT ON TABLE identidad.texto_de_medida_cuenta IS 'Módulo 01 — Identidad, Usuarios y Seguridad. Lo que se le dice a la persona sobre la medida de su cuenta: los hechos de los que se tiene que defender y, si se confirma, las razones para poder apelar.';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.expediente_medida_cuenta_id IS 'FK, IDX';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.tipo IS 'CK: HECHOS|RAZONES';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.relacion_con_cumplimiento IS 'CK: NINGUNA|TIENE|NO_SE_SABE';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.texto IS 'NULL';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.escrito_por IS 'FK';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.revision IS 'NULL, CK: APROBADO|DEVUELTO';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.observacion IS 'NULL';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.revisado_por IS 'FK, NULL';
COMMENT ON COLUMN identidad.texto_de_medida_cuenta.revisado_en IS 'NULL';
