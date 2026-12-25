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

COMMENT ON TABLE publicidad.paquete_asignado_socio IS 'Módulo 14 — Publicidad y Campañas. el paquete que un negocio tiene, o tuvo, habilitado.

Para qué sirve: es lo que miran los topes de R-PUB-32 en cada alta.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.socio_comercial_id IS 'el negocio; tiene que estar aprobado (R-PUB-31).';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.paquete_socio_id IS 'el paquete.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.asignado_por IS 'el operador; vacío si lo puso la migración.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.motivo IS 'por qué se cambió.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.clave_idempotencia IS 'repetir el pedido no lo asigna dos veces.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.vigente_desde IS 'desde cuándo vale.';
COMMENT ON COLUMN publicidad.paquete_asignado_socio.vigente_hasta IS 'hasta cuándo valió; vacío en el vigente (uno por negocio).';
