-- cribado_de_socio · módulo 14 — Publicidad y Campañas
-- clase de dominio: CribadoDeSocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.cribado_de_socio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  cribado_id                         UUID NOT NULL,
  sobre                              VARCHAR(12) NOT NULL,
  nombre                             VARCHAR(150) NOT NULL,
  documento                          VARCHAR(30) NOT NULL,
  representante_id                   UUID,
  resultado                          VARCHAR(25) NOT NULL,
  listas_simuladas                   BOOLEAN,
  resuelto_por                       UUID,
  resuelto_en                        TIMESTAMPTZ,
  liberado_por                       UUID,
  liberado_en                        TIMESTAMPTZ,
  creado_en                          TIMESTAMPTZ DEFAULT now() NOT NULL,
  CONSTRAINT pk_cribado_de_socio PRIMARY KEY (id),
  CONSTRAINT ck_cribado_de_socio_sobre CHECK (sobre IN ('BENEFICIARIO', 'NEGOCIO')),
  CONSTRAINT ck_cribado_de_socio_resultado CHECK (resultado IN ('COINCIDENCIA_POTENCIAL', 'CONFIRMADA', 'DESCARTADA', 'SIN_COINCIDENCIA'))
);

-- Evolucion: texto mas largo (ver LARGOS_AMPLIADOS en generar_ddl.py).
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns
              WHERE table_schema = 'publicidad' AND table_name = 'cribado_de_socio'
                AND column_name = 'documento' AND character_maximum_length < 30) THEN
    ALTER TABLE publicidad.cribado_de_socio ALTER COLUMN documento TYPE VARCHAR(30);
  END IF;
END $$;

COMMENT ON TABLE publicidad.cribado_de_socio IS 'Módulo 14 — Publicidad y Campañas. cada control en listas que se le hizo al negocio, a su representante o a un beneficiario final.

Para qué sirve: que una coincidencia no desaparezca. Sin resolver, o confirmada y sin liberar, frena al negocio aunque después cambien el dueño, el representante o los datos (R-PUB-35).';
COMMENT ON COLUMN publicidad.cribado_de_socio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.cribado_de_socio.socio_comercial_id IS 'el negocio.';
COMMENT ON COLUMN publicidad.cribado_de_socio.cribado_id IS 'el cribado de cumplimiento, por valor; una fila por cada uno.';
COMMENT ON COLUMN publicidad.cribado_de_socio.sobre IS 'NEGOCIO (con su representante) o BENEFICIARIO.';
COMMENT ON COLUMN publicidad.cribado_de_socio.nombre IS 'a quién se controló. Dato personal: no va a bitácoras.';
COMMENT ON COLUMN publicidad.cribado_de_socio.documento IS 'su documento o NIT; hacia afuera sale enmascarado.';
COMMENT ON COLUMN publicidad.cribado_de_socio.representante_id IS 'quién era el representante legal cuando se hizo; vacío en el de un beneficiario.';
COMMENT ON COLUMN publicidad.cribado_de_socio.resultado IS 'SIN_COINCIDENCIA, COINCIDENCIA_POTENCIAL, CONFIRMADA o DESCARTADA; se resuelve una vez.';
COMMENT ON COLUMN publicidad.cribado_de_socio.listas_simuladas IS 'si salió de listas inventadas para pruebas.';
COMMENT ON COLUMN publicidad.cribado_de_socio.resuelto_por IS 'el oficial de cumplimiento que la resolvió; no aprueba a este negocio.';
COMMENT ON COLUMN publicidad.cribado_de_socio.resuelto_en IS 'cuándo.';
COMMENT ON COLUMN publicidad.cribado_de_socio.liberado_por IS 'el oficial que levantó el freno de una confirmada; el motivo queda en cumplimiento.';
COMMENT ON COLUMN publicidad.cribado_de_socio.liberado_en IS 'cuándo; vacío mientras frena.';
COMMENT ON COLUMN publicidad.cribado_de_socio.creado_en IS 'cuándo se hizo el control.';
