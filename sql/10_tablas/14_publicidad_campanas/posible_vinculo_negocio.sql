-- posible_vinculo_negocio · módulo 14 — Publicidad y Campañas
-- clase de dominio: PosibleVinculoNegocio
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.posible_vinculo_negocio (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  socio_comercial_id                 UUID NOT NULL,
  beneficiario_final_socio_id        UUID NOT NULL,
  persona_id                         UUID NOT NULL,
  parecido                           VARCHAR(10) NOT NULL,
  estado                             VARCHAR(15) NOT NULL,
  abierto_en                         TIMESTAMPTZ DEFAULT now() NOT NULL,
  resuelto_por                       UUID,
  motivo                             VARCHAR(500),
  resuelto_en                        TIMESTAMPTZ,
  CONSTRAINT pk_posible_vinculo_negocio PRIMARY KEY (id),
  CONSTRAINT ck_posible_vinculo_negocio_parecido CHECK (parecido IN ('IGUAL', 'PARECIDO')),
  CONSTRAINT ck_posible_vinculo_negocio_estado CHECK (estado IN ('ABIERTO', 'MISMA_PERSONA', 'OTRA_PERSONA'))
);

COMMENT ON TABLE publicidad.posible_vinculo_negocio IS 'Módulo 14 — Publicidad y Campañas. la duda, sobre una persona del equipo, de si es la dueña declarada de un negocio.

Para qué sirve: que nadie decida sobre su propio negocio, sin que un homónimo quede acusado ni ocupe el lugar de la dueña verdadera: cada persona tiene su propio caso frente a cada dueño (R-PUB-35).';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.socio_comercial_id IS 'el negocio.';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.beneficiario_final_socio_id IS 'la dueña declarada; el caso vale para toda declaración con ese mismo documento.';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.persona_id IS 'la persona del equipo.';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.parecido IS 'IGUAL (todas las palabras del nombre más corto están en el otro; no decide hasta que se resuelva) o PARECIDO (coinciden un nombre y un apellido, con tolerancia a errores de tipeo; solo abre el caso).';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.estado IS 'ABIERTO, MISMA_PERSONA u OTRA_PERSONA; se resuelve una vez.';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.abierto_en IS 'cuándo se detectó.';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.resuelto_por IS 'quién lo resolvió; nunca la persona del caso ni alguien con un caso propio en ese negocio.';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.motivo IS 'con qué se comparó.';
COMMENT ON COLUMN publicidad.posible_vinculo_negocio.resuelto_en IS 'cuándo.';
