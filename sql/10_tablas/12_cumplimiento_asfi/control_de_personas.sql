-- control_de_personas · módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero
-- clase de dominio: ControlDePersonas
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS cumplimiento.control_de_personas (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  encendido                          BOOLEAN DEFAULT FALSE NOT NULL,
  exigido                            BOOLEAN DEFAULT FALSE NOT NULL,
  modo                               VARCHAR(12) NOT NULL,
  encendido_desde                    TIMESTAMPTZ,
  propuesto_por                      UUID,
  propuesto_en                       TIMESTAMPTZ,
  aprobado_por                       UUID,
  aprobado_en                        TIMESTAMPTZ,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_control_de_personas PRIMARY KEY (id),
  CONSTRAINT ck_control_de_personas_modo CHECK (modo IN ('APLICA', 'SOLO_CUENTA'))
);

COMMENT ON TABLE cumplimiento.control_de_personas IS 'Módulo 12 — Cumplimiento Regulatorio y Consumidor Financiero. Si el cribado de personas está encendido y qué efecto tiene. Es una sola fila.';
COMMENT ON COLUMN cumplimiento.control_de_personas.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN cumplimiento.control_de_personas.encendido IS 'los anota el servicio al arrancar. Apagado donde es exigido, suena ALR-42.';
COMMENT ON COLUMN cumplimiento.control_de_personas.exigido IS 'los anota el servicio al arrancar. Apagado donde es exigido, suena ALR-42.';
COMMENT ON COLUMN cumplimiento.control_de_personas.modo IS 'SOLO_CUENTA o APLICA. A quien se da de alta con el control encendido se lo controla en los dos.';
COMMENT ON COLUMN cumplimiento.control_de_personas.encendido_desde IS 'los anota el servicio al arrancar. Apagado donde es exigido, suena ALR-42.';
COMMENT ON COLUMN cumplimiento.control_de_personas.propuesto_por IS 'las dos personas de la decisión (R-UIF-25).';
COMMENT ON COLUMN cumplimiento.control_de_personas.propuesto_en IS 'las dos personas de la decisión (R-UIF-25).';
COMMENT ON COLUMN cumplimiento.control_de_personas.aprobado_por IS 'las dos personas de la decisión (R-UIF-25).';
COMMENT ON COLUMN cumplimiento.control_de_personas.aprobado_en IS 'las dos personas de la decisión (R-UIF-25).';
COMMENT ON COLUMN cumplimiento.control_de_personas.actualizado_en IS 'el último arranque.';
