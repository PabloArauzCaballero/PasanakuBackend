-- enlace_corto · módulo 14 — Publicidad y Campañas
-- clase de dominio: EnlaceCorto
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.enlace_corto (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  codigo                             VARCHAR(16) NOT NULL,
  nombre                             VARCHAR(80) NOT NULL,
  destino_vigente                    VARCHAR(2048),
  estado                             VARCHAR(12) NOT NULL,
  vence_en                           TIMESTAMPTZ,
  sin_app                            VARCHAR(8),
  version                            INTEGER DEFAULT 0 NOT NULL,
  creado_por                         UUID NOT NULL,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  actualizado_en                     TIMESTAMPTZ NOT NULL,
  CONSTRAINT pk_enlace_corto PRIMARY KEY (id),
  CONSTRAINT ck_enlace_corto_estado CHECK (estado IN ('ACTIVO', 'PAUSADO', 'SIN_DESTINO')),
  CONSTRAINT ck_enlace_corto_sin_app CHECK (sin_app IN ('TIENDA', 'WEB')),
  CONSTRAINT ck_enlace_corto_version CHECK (version >= 1)
);

COMMENT ON TABLE publicidad.enlace_corto IS 'Módulo 14 — Publicidad y Campañas. una dirección corta con su QR que lleva a un destino que se puede cambiar.

Para qué sirve: imprimir un QR una sola vez y corregir después a dónde lleva, pausarlo o ponerle vencimiento, sin volver a imprimir.';
COMMENT ON COLUMN publicidad.enlace_corto.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.enlace_corto.codigo IS 'lo que va en la dirección. Al azar, para que nadie recorra los demás sumando uno; no cambia nunca porque está impreso.';
COMMENT ON COLUMN publicidad.enlace_corto.nombre IS 'cómo lo reconoce quien lo administra. No es público.';
COMMENT ON COLUMN publicidad.enlace_corto.destino_vigente IS 'a dónde lleva hoy. Vacío hasta que haya un destino aprobado.';
COMMENT ON COLUMN publicidad.enlace_corto.estado IS 'SIN_DESTINO (espera aprobación), ACTIVO o PAUSADO.';
COMMENT ON COLUMN publicidad.enlace_corto.vence_en IS 'desde cuándo deja de redirigir. Vacío es sin vencimiento.';
COMMENT ON COLUMN publicidad.enlace_corto.sin_app IS 'a dónde va quien tiene un teléfono sin la app: WEB (el destino) o TIENDA.';
COMMENT ON COLUMN publicidad.enlace_corto.version IS 'sube con cada cambio; evita que dos personas se pisen.';
COMMENT ON COLUMN publicidad.enlace_corto.creado_por IS 'quién lo creó.';
COMMENT ON COLUMN publicidad.enlace_corto.creado_en IS 'cuándo se creó.';
COMMENT ON COLUMN publicidad.enlace_corto.actualizado_en IS 'cuándo cambió por última vez.';
