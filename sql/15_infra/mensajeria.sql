-- ADR-027 · infraestructura de mensajeria por esquema de servicio.
-- Generado por scripts/generar_ddl.py — no editar a mano.
-- estado_saga solo en los esquemas que orquestan una saga (ADR-028).

-- ── aportes ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS aportes.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_aportes_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE aportes.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_aportes_evtdom_estado,
  ADD CONSTRAINT ck_aportes_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_aportes_evtdom_despacho
  ON aportes.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_aportes_evtdom_tomado
  ON aportes.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_aportes_evtdom_agregado ON aportes.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE aportes.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS aportes.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_aportes_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE aportes.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS aportes.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_aportes_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_aportes_evtapart_evento FOREIGN KEY (evento_id) REFERENCES aportes.evento_dominio (id),
  CONSTRAINT ck_aportes_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_aportes_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_aportes_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_aportes_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_aportes_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_aportes_evtapart_abierto
  ON aportes.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE aportes.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS aportes.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE aportes.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- Estado de saga orquestada: se persiste el paso en la MISMA
-- transaccion que el efecto local; un @Scheduled barre las atascadas (ADR-028).
CREATE TABLE IF NOT EXISTS aportes.estado_saga (
  id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo_saga      VARCHAR(60) NOT NULL,
  clave_negocio  VARCHAR(120) NOT NULL,
  paso           SMALLINT    NOT NULL DEFAULT 0,
  estado         VARCHAR(15) NOT NULL DEFAULT 'INICIADA'
    CONSTRAINT ck_aportes_saga_estado
    CHECK (estado IN ('INICIADA','EN_CURSO','COMPLETADA','COMPENSANDO','COMPENSADA','FALLIDA')),
  datos          JSONB       NOT NULL DEFAULT '{}'::jsonb,
  creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
  actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT uq_aportes_saga_clave UNIQUE (tipo_saga, clave_negocio)
);
CREATE INDEX IF NOT EXISTS ix_aportes_saga_pendiente
  ON aportes.estado_saga (actualizado_en) WHERE estado IN ('INICIADA','EN_CURSO','COMPENSANDO');
COMMENT ON TABLE aportes.estado_saga IS 'Estado de saga orquestada por este servicio (ADR-028).';

-- Reenvio al mayor de hechos viejos que Kafka ya no guarda: quien, por que, cuantos y hasta donde llego.
CREATE TABLE IF NOT EXISTS aportes.corrida_de_atrasados (
  id                 UUID          NOT NULL DEFAULT gen_random_uuid(),
  persona            VARCHAR(100)  NOT NULL,
  motivo             VARCHAR(500)  NOT NULL,
  tipos              VARCHAR(500)  NOT NULL,
  desde              TIMESTAMPTZ   NOT NULL,
  hasta              TIMESTAMPTZ   NOT NULL,
  cantidad           INTEGER       NOT NULL,
  publicados         INTEGER       NOT NULL DEFAULT 0,
  ultimo_ocurrido_en TIMESTAMPTZ,
  ultimo_evento      UUID,
  iniciada_en        TIMESTAMPTZ   NOT NULL DEFAULT now(),
  terminada_en       TIMESTAMPTZ,
  CONSTRAINT pk_aportes_corratr PRIMARY KEY (id),
  CONSTRAINT ck_aportes_corratr_persona CHECK (btrim(persona) <> ''),
  CONSTRAINT ck_aportes_corratr_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_aportes_corratr_rango CHECK (desde < hasta),
  CONSTRAINT ck_aportes_corratr_cantidad CHECK (cantidad > 0 AND publicados BETWEEN 0 AND cantidad),
  CONSTRAINT ck_aportes_corratr_corte CHECK ((ultimo_evento IS NULL) = (ultimo_ocurrido_en IS NULL))
);
COMMENT ON TABLE aportes.corrida_de_atrasados IS 'Reenvios al mayor de hechos viejos que Kafka ya no guardaba.';

-- ── auditoria ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS auditoria.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_auditoria_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE auditoria.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_auditoria_evtdom_estado,
  ADD CONSTRAINT ck_auditoria_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_auditoria_evtdom_despacho
  ON auditoria.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_auditoria_evtdom_tomado
  ON auditoria.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_auditoria_evtdom_agregado ON auditoria.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE auditoria.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS auditoria.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_auditoria_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE auditoria.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS auditoria.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_auditoria_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_auditoria_evtapart_evento FOREIGN KEY (evento_id) REFERENCES auditoria.evento_dominio (id),
  CONSTRAINT ck_auditoria_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_auditoria_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_auditoria_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_auditoria_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_auditoria_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_auditoria_evtapart_abierto
  ON auditoria.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE auditoria.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS auditoria.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE auditoria.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS auditoria.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_auditoria_respidem PRIMARY KEY (id),
  CONSTRAINT ck_auditoria_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_auditoria_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_auditoria_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_auditoria_respidem_identidad
  ON auditoria.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_auditoria_respidem_expira ON auditoria.respuesta_idempotente (expira_en);
COMMENT ON TABLE auditoria.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';

-- ── conversaciones ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS conversaciones.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_conversaciones_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE conversaciones.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_conversaciones_evtdom_estado,
  ADD CONSTRAINT ck_conversaciones_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_conversaciones_evtdom_despacho
  ON conversaciones.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_conversaciones_evtdom_tomado
  ON conversaciones.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_conversaciones_evtdom_agregado ON conversaciones.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE conversaciones.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS conversaciones.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_conversaciones_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE conversaciones.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS conversaciones.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_conversaciones_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_conversaciones_evtapart_evento FOREIGN KEY (evento_id) REFERENCES conversaciones.evento_dominio (id),
  CONSTRAINT ck_conversaciones_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_conversaciones_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_conversaciones_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_conversaciones_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_conversaciones_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_conversaciones_evtapart_abierto
  ON conversaciones.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE conversaciones.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS conversaciones.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE conversaciones.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- ── cumplimiento ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS cumplimiento.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_cumplimiento_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE cumplimiento.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_cumplimiento_evtdom_estado,
  ADD CONSTRAINT ck_cumplimiento_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_cumplimiento_evtdom_despacho
  ON cumplimiento.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_cumplimiento_evtdom_tomado
  ON cumplimiento.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_cumplimiento_evtdom_agregado ON cumplimiento.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE cumplimiento.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS cumplimiento.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_cumplimiento_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE cumplimiento.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS cumplimiento.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_cumplimiento_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_cumplimiento_evtapart_evento FOREIGN KEY (evento_id) REFERENCES cumplimiento.evento_dominio (id),
  CONSTRAINT ck_cumplimiento_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_cumplimiento_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_cumplimiento_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_cumplimiento_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_cumplimiento_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_cumplimiento_evtapart_abierto
  ON cumplimiento.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE cumplimiento.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS cumplimiento.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE cumplimiento.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS cumplimiento.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_cumplimiento_respidem PRIMARY KEY (id),
  CONSTRAINT ck_cumplimiento_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_cumplimiento_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_cumplimiento_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_cumplimiento_respidem_identidad
  ON cumplimiento.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_cumplimiento_respidem_expira ON cumplimiento.respuesta_idempotente (expira_en);
COMMENT ON TABLE cumplimiento.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';

-- ── entregas ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS entregas.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_entregas_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE entregas.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_entregas_evtdom_estado,
  ADD CONSTRAINT ck_entregas_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_entregas_evtdom_despacho
  ON entregas.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_entregas_evtdom_tomado
  ON entregas.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_entregas_evtdom_agregado ON entregas.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE entregas.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS entregas.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_entregas_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE entregas.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS entregas.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_entregas_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_entregas_evtapart_evento FOREIGN KEY (evento_id) REFERENCES entregas.evento_dominio (id),
  CONSTRAINT ck_entregas_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_entregas_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_entregas_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_entregas_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_entregas_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_entregas_evtapart_abierto
  ON entregas.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE entregas.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS entregas.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE entregas.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- Estado de saga orquestada: se persiste el paso en la MISMA
-- transaccion que el efecto local; un @Scheduled barre las atascadas (ADR-028).
CREATE TABLE IF NOT EXISTS entregas.estado_saga (
  id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo_saga      VARCHAR(60) NOT NULL,
  clave_negocio  VARCHAR(120) NOT NULL,
  paso           SMALLINT    NOT NULL DEFAULT 0,
  estado         VARCHAR(15) NOT NULL DEFAULT 'INICIADA'
    CONSTRAINT ck_entregas_saga_estado
    CHECK (estado IN ('INICIADA','EN_CURSO','COMPLETADA','COMPENSANDO','COMPENSADA','FALLIDA')),
  datos          JSONB       NOT NULL DEFAULT '{}'::jsonb,
  creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
  actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT uq_entregas_saga_clave UNIQUE (tipo_saga, clave_negocio)
);
CREATE INDEX IF NOT EXISTS ix_entregas_saga_pendiente
  ON entregas.estado_saga (actualizado_en) WHERE estado IN ('INICIADA','EN_CURSO','COMPENSANDO');
COMMENT ON TABLE entregas.estado_saga IS 'Estado de saga orquestada por este servicio (ADR-028).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS entregas.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_entregas_respidem PRIMARY KEY (id),
  CONSTRAINT ck_entregas_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_entregas_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_entregas_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_entregas_respidem_identidad
  ON entregas.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_entregas_respidem_expira ON entregas.respuesta_idempotente (expira_en);
COMMENT ON TABLE entregas.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';

-- Reenvio al mayor de hechos viejos que Kafka ya no guarda: quien, por que, cuantos y hasta donde llego.
CREATE TABLE IF NOT EXISTS entregas.corrida_de_atrasados (
  id                 UUID          NOT NULL DEFAULT gen_random_uuid(),
  persona            VARCHAR(100)  NOT NULL,
  motivo             VARCHAR(500)  NOT NULL,
  tipos              VARCHAR(500)  NOT NULL,
  desde              TIMESTAMPTZ   NOT NULL,
  hasta              TIMESTAMPTZ   NOT NULL,
  cantidad           INTEGER       NOT NULL,
  publicados         INTEGER       NOT NULL DEFAULT 0,
  ultimo_ocurrido_en TIMESTAMPTZ,
  ultimo_evento      UUID,
  iniciada_en        TIMESTAMPTZ   NOT NULL DEFAULT now(),
  terminada_en       TIMESTAMPTZ,
  CONSTRAINT pk_entregas_corratr PRIMARY KEY (id),
  CONSTRAINT ck_entregas_corratr_persona CHECK (btrim(persona) <> ''),
  CONSTRAINT ck_entregas_corratr_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_entregas_corratr_rango CHECK (desde < hasta),
  CONSTRAINT ck_entregas_corratr_cantidad CHECK (cantidad > 0 AND publicados BETWEEN 0 AND cantidad),
  CONSTRAINT ck_entregas_corratr_corte CHECK ((ultimo_evento IS NULL) = (ultimo_ocurrido_en IS NULL))
);
COMMENT ON TABLE entregas.corrida_de_atrasados IS 'Reenvios al mayor de hechos viejos que Kafka ya no guardaba.';

-- ── erp ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS erp.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_erp_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE erp.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_erp_evtdom_estado,
  ADD CONSTRAINT ck_erp_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_erp_evtdom_despacho
  ON erp.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_erp_evtdom_tomado
  ON erp.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_erp_evtdom_agregado ON erp.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE erp.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS erp.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_erp_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE erp.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS erp.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_erp_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_erp_evtapart_evento FOREIGN KEY (evento_id) REFERENCES erp.evento_dominio (id),
  CONSTRAINT ck_erp_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_erp_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_erp_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_erp_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_erp_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_erp_evtapart_abierto
  ON erp.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE erp.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS erp.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE erp.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS erp.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_erp_respidem PRIMARY KEY (id),
  CONSTRAINT ck_erp_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_erp_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_erp_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_erp_respidem_identidad
  ON erp.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_erp_respidem_expira ON erp.respuesta_idempotente (expira_en);
COMMENT ON TABLE erp.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';

-- ── garantia ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS garantia.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_garantia_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE garantia.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_garantia_evtdom_estado,
  ADD CONSTRAINT ck_garantia_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_garantia_evtdom_despacho
  ON garantia.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_garantia_evtdom_tomado
  ON garantia.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_garantia_evtdom_agregado ON garantia.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE garantia.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS garantia.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_garantia_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE garantia.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS garantia.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_garantia_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_garantia_evtapart_evento FOREIGN KEY (evento_id) REFERENCES garantia.evento_dominio (id),
  CONSTRAINT ck_garantia_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_garantia_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_garantia_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_garantia_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_garantia_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_garantia_evtapart_abierto
  ON garantia.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE garantia.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS garantia.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE garantia.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- Estado de saga orquestada: se persiste el paso en la MISMA
-- transaccion que el efecto local; un @Scheduled barre las atascadas (ADR-028).
CREATE TABLE IF NOT EXISTS garantia.estado_saga (
  id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo_saga      VARCHAR(60) NOT NULL,
  clave_negocio  VARCHAR(120) NOT NULL,
  paso           SMALLINT    NOT NULL DEFAULT 0,
  estado         VARCHAR(15) NOT NULL DEFAULT 'INICIADA'
    CONSTRAINT ck_garantia_saga_estado
    CHECK (estado IN ('INICIADA','EN_CURSO','COMPLETADA','COMPENSANDO','COMPENSADA','FALLIDA')),
  datos          JSONB       NOT NULL DEFAULT '{}'::jsonb,
  creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
  actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT uq_garantia_saga_clave UNIQUE (tipo_saga, clave_negocio)
);
CREATE INDEX IF NOT EXISTS ix_garantia_saga_pendiente
  ON garantia.estado_saga (actualizado_en) WHERE estado IN ('INICIADA','EN_CURSO','COMPENSANDO');
COMMENT ON TABLE garantia.estado_saga IS 'Estado de saga orquestada por este servicio (ADR-028).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS garantia.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_garantia_respidem PRIMARY KEY (id),
  CONSTRAINT ck_garantia_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_garantia_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_garantia_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_garantia_respidem_identidad
  ON garantia.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_garantia_respidem_expira ON garantia.respuesta_idempotente (expira_en);
COMMENT ON TABLE garantia.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';

-- Reenvio al mayor de hechos viejos que Kafka ya no guarda: quien, por que, cuantos y hasta donde llego.
CREATE TABLE IF NOT EXISTS garantia.corrida_de_atrasados (
  id                 UUID          NOT NULL DEFAULT gen_random_uuid(),
  persona            VARCHAR(100)  NOT NULL,
  motivo             VARCHAR(500)  NOT NULL,
  tipos              VARCHAR(500)  NOT NULL,
  desde              TIMESTAMPTZ   NOT NULL,
  hasta              TIMESTAMPTZ   NOT NULL,
  cantidad           INTEGER       NOT NULL,
  publicados         INTEGER       NOT NULL DEFAULT 0,
  ultimo_ocurrido_en TIMESTAMPTZ,
  ultimo_evento      UUID,
  iniciada_en        TIMESTAMPTZ   NOT NULL DEFAULT now(),
  terminada_en       TIMESTAMPTZ,
  CONSTRAINT pk_garantia_corratr PRIMARY KEY (id),
  CONSTRAINT ck_garantia_corratr_persona CHECK (btrim(persona) <> ''),
  CONSTRAINT ck_garantia_corratr_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_garantia_corratr_rango CHECK (desde < hasta),
  CONSTRAINT ck_garantia_corratr_cantidad CHECK (cantidad > 0 AND publicados BETWEEN 0 AND cantidad),
  CONSTRAINT ck_garantia_corratr_corte CHECK ((ultimo_evento IS NULL) = (ultimo_ocurrido_en IS NULL))
);
COMMENT ON TABLE garantia.corrida_de_atrasados IS 'Reenvios al mayor de hechos viejos que Kafka ya no guardaba.';

-- ── grupos ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS grupos.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_grupos_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE grupos.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_grupos_evtdom_estado,
  ADD CONSTRAINT ck_grupos_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_grupos_evtdom_despacho
  ON grupos.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_grupos_evtdom_tomado
  ON grupos.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_grupos_evtdom_agregado ON grupos.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE grupos.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS grupos.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_grupos_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE grupos.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS grupos.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_grupos_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_grupos_evtapart_evento FOREIGN KEY (evento_id) REFERENCES grupos.evento_dominio (id),
  CONSTRAINT ck_grupos_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_grupos_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_grupos_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_grupos_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_grupos_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_grupos_evtapart_abierto
  ON grupos.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE grupos.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS grupos.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE grupos.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- ── identidad ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS identidad.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_identidad_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE identidad.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_identidad_evtdom_estado,
  ADD CONSTRAINT ck_identidad_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_identidad_evtdom_despacho
  ON identidad.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_identidad_evtdom_tomado
  ON identidad.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_identidad_evtdom_agregado ON identidad.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE identidad.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS identidad.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_identidad_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE identidad.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS identidad.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_identidad_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_identidad_evtapart_evento FOREIGN KEY (evento_id) REFERENCES identidad.evento_dominio (id),
  CONSTRAINT ck_identidad_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_identidad_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_identidad_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_identidad_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_identidad_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_identidad_evtapart_abierto
  ON identidad.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE identidad.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS identidad.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE identidad.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- ── inversiones ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS inversiones.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_inversiones_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE inversiones.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_inversiones_evtdom_estado,
  ADD CONSTRAINT ck_inversiones_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_inversiones_evtdom_despacho
  ON inversiones.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_inversiones_evtdom_tomado
  ON inversiones.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_inversiones_evtdom_agregado ON inversiones.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE inversiones.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS inversiones.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_inversiones_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE inversiones.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS inversiones.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_inversiones_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_inversiones_evtapart_evento FOREIGN KEY (evento_id) REFERENCES inversiones.evento_dominio (id),
  CONSTRAINT ck_inversiones_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_inversiones_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_inversiones_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_inversiones_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_inversiones_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_inversiones_evtapart_abierto
  ON inversiones.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE inversiones.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS inversiones.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE inversiones.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- ── kyc ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS kyc.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_kyc_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE kyc.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_kyc_evtdom_estado,
  ADD CONSTRAINT ck_kyc_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_kyc_evtdom_despacho
  ON kyc.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_kyc_evtdom_tomado
  ON kyc.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_kyc_evtdom_agregado ON kyc.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE kyc.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS kyc.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_kyc_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE kyc.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS kyc.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_kyc_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_kyc_evtapart_evento FOREIGN KEY (evento_id) REFERENCES kyc.evento_dominio (id),
  CONSTRAINT ck_kyc_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_kyc_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_kyc_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_kyc_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_kyc_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_kyc_evtapart_abierto
  ON kyc.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE kyc.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS kyc.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE kyc.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- ── notificaciones ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS notificaciones.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_notificaciones_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE notificaciones.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_notificaciones_evtdom_estado,
  ADD CONSTRAINT ck_notificaciones_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_notificaciones_evtdom_despacho
  ON notificaciones.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_notificaciones_evtdom_tomado
  ON notificaciones.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_notificaciones_evtdom_agregado ON notificaciones.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE notificaciones.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS notificaciones.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_notificaciones_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE notificaciones.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS notificaciones.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_notificaciones_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_notificaciones_evtapart_evento FOREIGN KEY (evento_id) REFERENCES notificaciones.evento_dominio (id),
  CONSTRAINT ck_notificaciones_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_notificaciones_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_notificaciones_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_notificaciones_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_notificaciones_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_notificaciones_evtapart_abierto
  ON notificaciones.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE notificaciones.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS notificaciones.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE notificaciones.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS notificaciones.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_notificaciones_respidem PRIMARY KEY (id),
  CONSTRAINT ck_notificaciones_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_notificaciones_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_notificaciones_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_notificaciones_respidem_identidad
  ON notificaciones.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_notificaciones_respidem_expira ON notificaciones.respuesta_idempotente (expira_en);
COMMENT ON TABLE notificaciones.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';

-- ── nucleo_financiero ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS nucleo_financiero.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_nucleo_financiero_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE nucleo_financiero.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_nucleo_financiero_evtdom_estado,
  ADD CONSTRAINT ck_nucleo_financiero_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_nucleo_financiero_evtdom_despacho
  ON nucleo_financiero.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_nucleo_financiero_evtdom_tomado
  ON nucleo_financiero.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_nucleo_financiero_evtdom_agregado ON nucleo_financiero.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE nucleo_financiero.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS nucleo_financiero.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_nucleo_financiero_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE nucleo_financiero.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS nucleo_financiero.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_nucleo_financiero_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_nucleo_financiero_evtapart_evento FOREIGN KEY (evento_id) REFERENCES nucleo_financiero.evento_dominio (id),
  CONSTRAINT ck_nucleo_financiero_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_nucleo_financiero_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_nucleo_financiero_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_nucleo_financiero_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_nucleo_financiero_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_nucleo_financiero_evtapart_abierto
  ON nucleo_financiero.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE nucleo_financiero.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS nucleo_financiero.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE nucleo_financiero.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- ── organizador ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS organizador.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_organizador_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE organizador.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_organizador_evtdom_estado,
  ADD CONSTRAINT ck_organizador_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_organizador_evtdom_despacho
  ON organizador.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_organizador_evtdom_tomado
  ON organizador.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_organizador_evtdom_agregado ON organizador.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE organizador.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS organizador.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_organizador_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE organizador.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS organizador.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_organizador_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_organizador_evtapart_evento FOREIGN KEY (evento_id) REFERENCES organizador.evento_dominio (id),
  CONSTRAINT ck_organizador_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_organizador_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_organizador_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_organizador_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_organizador_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_organizador_evtapart_abierto
  ON organizador.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE organizador.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS organizador.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE organizador.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- ── publicidad ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS publicidad.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_publicidad_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE publicidad.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_publicidad_evtdom_estado,
  ADD CONSTRAINT ck_publicidad_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_publicidad_evtdom_despacho
  ON publicidad.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_publicidad_evtdom_tomado
  ON publicidad.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_publicidad_evtdom_agregado ON publicidad.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE publicidad.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS publicidad.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_publicidad_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE publicidad.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS publicidad.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_publicidad_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_publicidad_evtapart_evento FOREIGN KEY (evento_id) REFERENCES publicidad.evento_dominio (id),
  CONSTRAINT ck_publicidad_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_publicidad_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_publicidad_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_publicidad_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_publicidad_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_publicidad_evtapart_abierto
  ON publicidad.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE publicidad.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS publicidad.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE publicidad.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS publicidad.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_publicidad_respidem PRIMARY KEY (id),
  CONSTRAINT ck_publicidad_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_publicidad_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_publicidad_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_publicidad_respidem_identidad
  ON publicidad.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_publicidad_respidem_expira ON publicidad.respuesta_idempotente (expira_en);
COMMENT ON TABLE publicidad.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';

-- ── tarifas ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS tarifas.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_tarifas_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE tarifas.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_tarifas_evtdom_estado,
  ADD CONSTRAINT ck_tarifas_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_tarifas_evtdom_despacho
  ON tarifas.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_tarifas_evtdom_tomado
  ON tarifas.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_tarifas_evtdom_agregado ON tarifas.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE tarifas.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS tarifas.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_tarifas_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE tarifas.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS tarifas.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_tarifas_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_tarifas_evtapart_evento FOREIGN KEY (evento_id) REFERENCES tarifas.evento_dominio (id),
  CONSTRAINT ck_tarifas_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_tarifas_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_tarifas_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_tarifas_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_tarifas_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_tarifas_evtapart_abierto
  ON tarifas.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE tarifas.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS tarifas.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE tarifas.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- Estado de saga orquestada: se persiste el paso en la MISMA
-- transaccion que el efecto local; un @Scheduled barre las atascadas (ADR-028).
CREATE TABLE IF NOT EXISTS tarifas.estado_saga (
  id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo_saga      VARCHAR(60) NOT NULL,
  clave_negocio  VARCHAR(120) NOT NULL,
  paso           SMALLINT    NOT NULL DEFAULT 0,
  estado         VARCHAR(15) NOT NULL DEFAULT 'INICIADA'
    CONSTRAINT ck_tarifas_saga_estado
    CHECK (estado IN ('INICIADA','EN_CURSO','COMPLETADA','COMPENSANDO','COMPENSADA','FALLIDA')),
  datos          JSONB       NOT NULL DEFAULT '{}'::jsonb,
  creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
  actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT uq_tarifas_saga_clave UNIQUE (tipo_saga, clave_negocio)
);
CREATE INDEX IF NOT EXISTS ix_tarifas_saga_pendiente
  ON tarifas.estado_saga (actualizado_en) WHERE estado IN ('INICIADA','EN_CURSO','COMPENSANDO');
COMMENT ON TABLE tarifas.estado_saga IS 'Estado de saga orquestada por este servicio (ADR-028).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS tarifas.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_tarifas_respidem PRIMARY KEY (id),
  CONSTRAINT ck_tarifas_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_tarifas_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_tarifas_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_tarifas_respidem_identidad
  ON tarifas.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_tarifas_respidem_expira ON tarifas.respuesta_idempotente (expira_en);
COMMENT ON TABLE tarifas.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';

-- Reenvio al mayor de hechos viejos que Kafka ya no guarda: quien, por que, cuantos y hasta donde llego.
CREATE TABLE IF NOT EXISTS tarifas.corrida_de_atrasados (
  id                 UUID          NOT NULL DEFAULT gen_random_uuid(),
  persona            VARCHAR(100)  NOT NULL,
  motivo             VARCHAR(500)  NOT NULL,
  tipos              VARCHAR(500)  NOT NULL,
  desde              TIMESTAMPTZ   NOT NULL,
  hasta              TIMESTAMPTZ   NOT NULL,
  cantidad           INTEGER       NOT NULL,
  publicados         INTEGER       NOT NULL DEFAULT 0,
  ultimo_ocurrido_en TIMESTAMPTZ,
  ultimo_evento      UUID,
  iniciada_en        TIMESTAMPTZ   NOT NULL DEFAULT now(),
  terminada_en       TIMESTAMPTZ,
  CONSTRAINT pk_tarifas_corratr PRIMARY KEY (id),
  CONSTRAINT ck_tarifas_corratr_persona CHECK (btrim(persona) <> ''),
  CONSTRAINT ck_tarifas_corratr_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_tarifas_corratr_rango CHECK (desde < hasta),
  CONSTRAINT ck_tarifas_corratr_cantidad CHECK (cantidad > 0 AND publicados BETWEEN 0 AND cantidad),
  CONSTRAINT ck_tarifas_corratr_corte CHECK ((ultimo_evento IS NULL) = (ultimo_ocurrido_en IS NULL))
);
COMMENT ON TABLE tarifas.corrida_de_atrasados IS 'Reenvios al mayor de hechos viejos que Kafka ya no guardaba.';

-- ── transparencia ──
-- Outbox del servicio: se escribe en la MISMA transaccion del caso
-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).
CREATE TABLE IF NOT EXISTS transparencia.evento_dominio (
  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
  tipo                VARCHAR(60) NOT NULL,
  version             VARCHAR(10) NOT NULL DEFAULT '1',
  agregado            VARCHAR(40) NOT NULL,
  agregado_id         UUID        NOT NULL,
  payload             JSONB       NOT NULL,
  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,
  correlation_id      UUID        NOT NULL,
  causation_id        UUID,
  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),
  publicado_en        TIMESTAMPTZ,
  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
    CONSTRAINT ck_transparencia_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),
  intentos            SMALLINT    NOT NULL DEFAULT 0,
  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red
  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la
  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las
  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el
  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por
  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.
  tomado_en           TIMESTAMPTZ,
  tomado_por          VARCHAR(100),
  ultimo_error        TEXT,
  proximo_intento_en  TIMESTAMPTZ
);
-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la
-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de
-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK
-- que solo se amplia, asi que ninguna fila existente queda invalida.
ALTER TABLE transparencia.evento_dominio
  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),
  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,
  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,
  DROP CONSTRAINT IF EXISTS ck_transparencia_evtdom_estado,
  ADD CONSTRAINT ck_transparencia_evtdom_estado
    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));
-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para
-- reintentar (proximo_intento_en nulo o ya paso).
CREATE INDEX IF NOT EXISTS ix_transparencia_evtdom_despacho
  ON transparencia.evento_dominio (ocurrido_en) WHERE estado = 'PENDIENTE';
-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes
-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.
CREATE INDEX IF NOT EXISTS ix_transparencia_evtdom_tomado
  ON transparencia.evento_dominio (tomado_en) WHERE estado = 'TOMADO';
-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior
-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,
-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).
CREATE INDEX IF NOT EXISTS ix_transparencia_evtdom_agregado ON transparencia.evento_dominio (agregado_id, ocurrido_en, id) WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');
COMMENT ON TABLE transparencia.evento_dominio IS 'Outbox transaccional del servicio (ADR-027).';

-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.
CREATE TABLE IF NOT EXISTS transparencia.evento_consumido (
  id_evento    UUID        NOT NULL,
  consumidor   VARCHAR(60) NOT NULL,
  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT pk_transparencia_evtcons PRIMARY KEY (id_evento, consumidor)
);
COMMENT ON TABLE transparencia.evento_consumido IS 'Marca de evento ya consumido, por consumidor (ADR-027).';

-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.
CREATE TABLE IF NOT EXISTS transparencia.evento_apartado (
  id             UUID         NOT NULL DEFAULT gen_random_uuid(),
  evento_id      UUID         NOT NULL,
  motivo         VARCHAR(500) NOT NULL,
  propuesto_por  VARCHAR(100) NOT NULL,
  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
  confirmado_por VARCHAR(100),
  confirmado_en  TIMESTAMPTZ,
  vuelto_por     VARCHAR(100),
  vuelto_en      TIMESTAMPTZ,
  motivo_vuelta  VARCHAR(500),
  CONSTRAINT pk_transparencia_evtapart PRIMARY KEY (id),
  CONSTRAINT fk_transparencia_evtapart_evento FOREIGN KEY (evento_id) REFERENCES transparencia.evento_dominio (id),
  CONSTRAINT ck_transparencia_evtapart_motivo CHECK (length(btrim(motivo)) >= 10),
  CONSTRAINT ck_transparencia_evtapart_propone CHECK (btrim(propuesto_por) <> ''),
  CONSTRAINT ck_transparencia_evtapart_dos CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),
  CONSTRAINT ck_transparencia_evtapart_confirma CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),
  CONSTRAINT ck_transparencia_evtapart_vuelta CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)
    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_transparencia_evtapart_abierto
  ON transparencia.evento_apartado (evento_id) WHERE vuelto_en IS NULL;
COMMENT ON TABLE transparencia.evento_apartado IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';

-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).
CREATE TABLE IF NOT EXISTS transparencia.shedlock (
  name       VARCHAR(64)  PRIMARY KEY,
  lock_until TIMESTAMPTZ  NOT NULL,
  locked_at  TIMESTAMPTZ  NOT NULL,
  locked_by  VARCHAR(255) NOT NULL
);
COMMENT ON TABLE transparencia.shedlock IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';

-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).
-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).
CREATE TABLE IF NOT EXISTS transparencia.respuesta_idempotente (
  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),
  usuario_id         UUID         NOT NULL,
  operacion          VARCHAR(40)  NOT NULL,
  clave_idempotencia VARCHAR(100) NOT NULL,
  hash_solicitud     VARCHAR(64)  NOT NULL,
  codigo_http        SMALLINT     NOT NULL,
  cuerpo_respuesta   JSONB        NOT NULL,
  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
  expira_en          TIMESTAMPTZ  NOT NULL,
  CONSTRAINT pk_transparencia_respidem PRIMARY KEY (id),
  CONSTRAINT ck_transparencia_respidem_hash CHECK (length(hash_solicitud) = 64),
  CONSTRAINT ck_transparencia_respidem_expira CHECK (expira_en > registrada_en),
  CONSTRAINT ck_transparencia_respidem_http CHECK (codigo_http BETWEEN 100 AND 599)
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_transparencia_respidem_identidad
  ON transparencia.respuesta_idempotente (usuario_id, clave_idempotencia, operacion);
CREATE INDEX IF NOT EXISTS ix_transparencia_respidem_expira ON transparencia.respuesta_idempotente (expira_en);
COMMENT ON TABLE transparencia.respuesta_idempotente IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';
