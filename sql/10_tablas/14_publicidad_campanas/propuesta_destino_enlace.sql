-- propuesta_destino_enlace · módulo 14 — Publicidad y Campañas
-- clase de dominio: PropuestaDestinoEnlace
-- Generado por scripts/generar_ddl.py — no editar a mano.

CREATE TABLE IF NOT EXISTS publicidad.propuesta_destino_enlace (
  id                                 UUID DEFAULT gen_random_uuid() NOT NULL,
  enlace_corto_id                    UUID NOT NULL,
  destino                            VARCHAR(2048) NOT NULL,
  anfitrion                          VARCHAR(253) NOT NULL,
  via                                VARCHAR(16) NOT NULL,
  estado                             VARCHAR(12) NOT NULL,
  motivo                             VARCHAR(300),
  propuesta_por                      UUID NOT NULL,
  propuesta_en                       TIMESTAMPTZ NOT NULL,
  resuelta_por                       UUID,
  resuelta_en                        TIMESTAMPTZ,
  motivo_decision                    VARCHAR(300),
  CONSTRAINT pk_propuesta_destino_enlace PRIMARY KEY (id),
  CONSTRAINT ck_propuesta_destino_enlace_via CHECK (via IN ('LISTA_PERMITIDA', 'OTRA_PERSONA')),
  CONSTRAINT ck_propuesta_destino_enlace_estado CHECK (estado IN ('APROBADA', 'PENDIENTE', 'RECHAZADA', 'REEMPLAZADA'))
);

COMMENT ON TABLE publicidad.propuesta_destino_enlace IS 'Módulo 14 — Publicidad y Campañas. cada destino que alguien quiso ponerle a un enlace, con su decisión.

Para qué sirve: que un destino fuera de la lista permitida no se publique hasta que lo mire otra persona.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.id IS 'Identificador estable de la fila (UUID). Es lo único que se loguea o viaja entre servicios.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.enlace_corto_id IS 'el enlace que cambiaría.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.destino IS 'la dirección completa propuesta, siempre https.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.anfitrion IS 'el dominio del destino, tal como lo interpreta el navegador; es lo que mira quien aprueba.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.via IS 'LISTA_PERMITIDA si el dominio ya estaba autorizado, OTRA_PERSONA si hubo que pedir aprobación.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.estado IS 'PENDIENTE, APROBADA, RECHAZADA o REEMPLAZADA (se propuso otra antes de decidir).';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.motivo IS 'por qué se pidió el cambio.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.propuesta_por IS 'quién lo pidió.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.propuesta_en IS 'cuándo se pidió.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.resuelta_por IS 'quién decidió; nunca la misma persona que lo pidió.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.resuelta_en IS 'cuándo se decidió.';
COMMENT ON COLUMN publicidad.propuesta_destino_enlace.motivo_decision IS 'por qué se rechazó, o el comentario de quien aprobó.';
