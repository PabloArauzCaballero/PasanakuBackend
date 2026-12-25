-- paquete_asignado_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: PaqueteAsignadoSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.paquete_asignado_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  paquete_socio_id                   UUID NOT NULL,
  asignado_por                       UUID,
  motivo                             VARCHAR(300),
  clave_idempotencia                 VARCHAR(100) NOT NULL,
  vigente_desde                      TIMESTAMPTZ NOT NULL,
  vigente_hasta                      TIMESTAMPTZ,
  CONSTRAINT pk_paquete_asignado_socio PRIMARY KEY (id)
);

COMMENT ON TABLE publicidad.paquete_asignado_socio IS 'Módulo 14 — Publicidad y Campañas. Que un partner se anuncie dentro de la app sin inventar un segundo cobro';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.socio_comercial_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.paquete_socio_id IS 'FK, IDX';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.asignado_por IS 'FK, NULL';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.motivo IS 'NULL';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.clave_idempotencia IS 'Clave que vuelve idempotente la operación: un reintento con la misma clave no repite el efecto (regla 91.1.4).';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.vigente_desde IS 'Desde cuándo rige esta versión de la fila: las condiciones se versionan, no se pisan.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.vigente_hasta IS 'Hasta cuándo rigió esta versión; vacía mientras sigue vigente.';
