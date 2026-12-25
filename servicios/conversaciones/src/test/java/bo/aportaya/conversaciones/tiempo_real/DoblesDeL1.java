package bo.aportaya.conversaciones.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.AccesoAConversaciones;
import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes;
import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.puertos.DependenciaNoDisponible;
import bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * DOBLES DECLARADOS (regla 65) de los puertos congelados que implementa el lote L1: {@link AccesoAConversaciones},
 * {@link MiembrosDelSocio} y {@link EnvioDeMensajes}. Cumplen el contrato de LOTES-OLA-3.md escribiendo y leyendo las
 * filas REALES del modelo 17 (mensaje, evento_conversacion con version, outbox {@code evento_publicado}), como lo hara
 * L1. Nada verificado con estos dobles se declara verificado contra L1 real (No cubierto del REPORTE).
 *
 * <p>Tres niveles: correcto (guardado / repetido con el mismo idCliente), limite (conversacion bloqueada →
 * AP-CU152-01; limite → 429) e invalido (conversacion ajena → sin acceso; dependencia caida →
 * {@link DependenciaNoDisponible}).
 */
final class DoblesDeL1 {

    private DoblesDeL1() {}

    /**
     * L1 lee y escribe con el rol de sistema dentro de su transaccion ({@code TransaccionDelChat}). El doble hace del otro
     * lado, asi que entra como dueno; el codigo bajo prueba de este lote (L2) entra con {@code svc_conversaciones}.
     */
    private static final class Dueno {
        static final DSLContext DSL_DEL_OTRO_LADO;
        static final TransactionTemplate TX;

        static {
            var fuente = ComoElServicio.dueno();
            DSL_DEL_OTRO_LADO = org.jooq.impl.DSL.using(
                    new org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy(fuente),
                    org.jooq.SQLDialect.POSTGRES);
            TX = new TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(fuente));
        }
    }

    /** Lado de la persona: cliente de la conversacion, o miembro ADMIN/ATENCION activo del socio en la replica. */
    static final class Acceso implements AccesoAConversaciones {
        private final DSLContext dsl;
        final AtomicBoolean caido = new AtomicBoolean(false);

        Acceso() {
            this.dsl = Dueno.DSL_DEL_OTRO_LADO;
        }

        @Override
        public Optional<Lado> ladoDe(UUID actor, UUID conversacionId) {
            if (caido.get()) {
                throw new DependenciaNoDisponible("acceso", null);
            }
            Record c = dsl.fetchOne(
                    "SELECT cliente_id, socio_comercial_id FROM conversaciones.conversacion WHERE id = ?",
                    conversacionId);
            if (c == null) {
                return Optional.empty();
            }
            if (actor.equals(c.get(0, UUID.class))) {
                return Optional.of(Lado.CLIENTE);
            }
            return new Miembros()
                    .rolActivo(c.get(1, UUID.class), actor)
                    .filter(RolDeSocio::atiendeChats)
                    .map(r -> Lado.SOCIO);
        }
    }

    /** La replica {@code miembro_socio_chat} (Ola 2 publica el evento; aca se escribe con la fixtura). */
    static final class Miembros implements MiembrosDelSocio {
        private final DSLContext dsl;

        Miembros() {
            this.dsl = Dueno.DSL_DEL_OTRO_LADO;
        }

        @Override
        public Optional<RolDeSocio> rolActivo(UUID socioId, UUID usuarioId) {
            return Optional.ofNullable(dsl.fetchOne(
                            """
                            SELECT rol FROM conversaciones.miembro_socio_chat
                            WHERE socio_comercial_id = ? AND usuario_id = ? AND activo
                            """,
                            socioId,
                            usuarioId))
                    .map(r -> RolDeSocio.valueOf(r.get(0, String.class)));
        }

        @Override
        public List<UUID> sociosQueAtiende(UUID usuarioId) {
            return dsl.fetch(
                            """
                            SELECT socio_comercial_id FROM conversaciones.miembro_socio_chat
                            WHERE usuario_id = ? AND activo AND rol IN ('ADMIN', 'ATENCION')
                            """,
                            usuarioId)
                    .map(r -> r.get(0, UUID.class));
        }
    }

    /** CU-152 como lo promete L1: una transaccion con mensaje, contadores, evento del feed y outbox. */
    static final class Envio implements EnvioDeMensajes {
        private final DSLContext dsl;
        private final TransactionTemplate transaccion;
        private final Acceso acceso;
        private final Outbox outbox = new Outbox("conversaciones");
        final AtomicBoolean limite = new AtomicBoolean(false);

        Envio() {
            this.dsl = Dueno.DSL_DEL_OTRO_LADO;
            this.transaccion = Dueno.TX;
            this.acceso = new Acceso();
        }

        @Override
        public MensajeGuardado enviar(UUID actor, UUID conversacionId, MensajeAEnviar mensaje) {
            Lado lado = acceso.ladoDe(actor, conversacionId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(152, 6), "sin acceso"));
            if (limite.get()) {
                throw new LimiteDeUsoExcedido(Duration.ofSeconds(30));
            }
            return transaccion.execute(estado -> guardar(actor, conversacionId, mensaje, lado));
        }

        private MensajeGuardado guardar(UUID actor, UUID conversacionId, MensajeAEnviar m, Lado lado) {
            Record conv = dsl.fetchOne(
                    """
                    SELECT cliente_id, socio_comercial_id, bloqueada_por_cliente_en IS NOT NULL
                    OR bloqueada_por_socio_en IS NOT NULL FROM conversaciones.conversacion
                    WHERE id = ? FOR UPDATE
                    """,
                    conversacionId);
            Record previo = dsl.fetchOne(
                    """
                    SELECT m.id, m.secuencia, e.version FROM conversaciones.mensaje_chat m
                    JOIN conversaciones.evento_conversacion e ON e.mensaje_chat_id = m.id
                    AND e.tipo = 'MENSAJE_NUEVO' WHERE m.autor_id = ? AND m.id_cliente = ?
                    """,
                    actor,
                    m.idCliente());
            if (previo != null) {
                return new MensajeGuardado(
                        previo.get(0, UUID.class), previo.get(1, Long.class), previo.get(2, Long.class), true);
            }
            if (Boolean.TRUE.equals(conv.get(2, Boolean.class))) {
                throw new ErrorDeNegocio(CodigoError.de(152, 1), "La conversacion esta bloqueada");
            }
            Record contadores = dsl.fetchOne(
                    """
                    UPDATE conversaciones.conversacion SET ultima_secuencia = ultima_secuencia + 1,
                    ultima_version = ultima_version + 1, ultimo_mensaje_en = now() WHERE id = ?
                    RETURNING ultima_secuencia, ultima_version
                    """,
                    conversacionId);
            long secuencia = contadores.get(0, Long.class);
            long version = contadores.get(1, Long.class);
            UUID id = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO conversaciones.mensaje_chat (id, conversacion_id, secuencia, autor_id, lado, id_cliente,
                        tipo, texto, estado_moderacion, retener_hasta, enviado_en)
                    VALUES (?, ?, ?, ?, ?, ?, 'TEXTO', ?, 'VISIBLE', now() + interval '730 days', now())
                    """,
                    id,
                    conversacionId,
                    secuencia,
                    actor,
                    lado.name(),
                    m.idCliente(),
                    m.texto());
            dsl.execute(
                    """
                    INSERT INTO conversaciones.evento_conversacion
                        (id, conversacion_id, version, tipo, mensaje_chat_id, datos, ocurrido_en)
                    VALUES (gen_random_uuid(), ?, ?, 'MENSAJE_NUEVO', ?, '{}'::jsonb, now())
                    """,
                    conversacionId,
                    version,
                    id);
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "conversaciones.evento_publicado",
                            "conversacion",
                            conversacionId,
                            Map.of(
                                    "conversacionId", conversacionId.toString(),
                                    "version", version,
                                    "tipoEvento", "MENSAJE_NUEVO",
                                    "mensajeId", id.toString(),
                                    "clienteId", conv.get(0, UUID.class).toString(),
                                    "socioId", conv.get(1, UUID.class).toString(),
                                    "ocurridoEn", java.time.OffsetDateTime.now().toString()),
                            UUID.randomUUID()));
            return new MensajeGuardado(id, secuencia, version, false);
        }
    }
}
