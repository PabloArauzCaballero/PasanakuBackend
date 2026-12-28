-- indicador_en_curso · módulo 09 — Auditoría, Reportes y Cumplimiento
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS auditoria.indicador_en_curso (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(40) NOT NULL,
  nombre                             VARCHAR(80) NOT NULL,
  unidad                             VARCHAR(15) NOT NULL,
  periodo                            VARCHAR(10) NOT NULL,
  valor                              NUMERIC(16,4) NOT NULL,
  casos                              INTEGER NOT NULL,
  calculado_en                       TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_indicador_en_curso PRIMARY KEY (id),
  CONSTRAINT ck_indicador_en_curso_unidad CHECK (unidad IN ('CONTEO'))
);

COMMENT ON TABLE auditoria.indicador_en_curso IS 'Módulo 09 — Auditoría, Reportes y Cumplimiento. Las cantidades del mes que todavía no terminó, provisorias: solo de indicadores sin mínimo de personas. Nunca un importe, un promedio ni un porcentaje.';
COMMENT ON COLUMN auditoria.indicador_en_curso.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN auditoria.indicador_en_curso.codigo IS 'UQ+unidad+periodo';
COMMENT ON COLUMN auditoria.indicador_en_curso.unidad IS 'CK: CONTEO |';
