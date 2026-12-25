package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.Canal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code notificacion}, {@code bandeja_entrada} y {@code canal_vinculado}. */
@Component
public class NotificacionRepositorio {

    /**
     * La notificacion, deduplicada por {@code clave_deduplicacion}.
     *
     * <p>Devuelve la existente si ya estaba: el consumidor del outbox puede recibir el
     * mismo evento dos veces, y dos avisos identicos al mismo destinatario son un
     * defecto visible para la persona, no un detalle interno.
     */
    public Registro registrar(
            DSLContext dsl,
            UUID usuarioId,
            UUID eventoId,
            String prioridad,
            String contextoJson,
            String claveDeduplicacion,
            String estado,
            OffsetDateTime programadaPara,
            UUID correlationId,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        int filas = dsl.insertInto(DSL.table(DSL.name("notificaciones", "notificacion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("evento_id", UUID.class), eventoId)
                .set(DSL.field("prioridad", String.class), prioridad)
                .set(DSL.field("contexto", JSONB.class), JSONB.valueOf(contextoJson))
                .set(DSL.field("clave_deduplicacion", String.class), claveDeduplicacion)
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("programada_para", OffsetDateTime.class), programadaPara)
                .set(DSL.field("creada_en", OffsetDateTime.class), ahora)
                .set(DSL.field("correlation_id", UUID.class), correlationId)
                .onConflictDoNothing()
                .execute();

        if (filas > 0) {
            return new Registro(id, true);
        }
        UUID existente = dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("notificaciones", "notificacion")))
                .where(DSL.field("clave_deduplicacion").eq(claveDeduplicacion))
                .fetchOne(DSL.field("id", UUID.class));
        return new Registro(existente, false);
    }

    public void cambiarEstado(DSLContext dsl, UUID notificacionId, String estado, OffsetDateTime finalizadaEn) {
        dsl.update(DSL.table(DSL.name("notificaciones", "notificacion")))
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("finalizada_en", OffsetDateTime.class), finalizadaEn)
                .where(DSL.field("id", UUID.class).eq(notificacionId))
                .execute();
    }

    /**
     * La bandeja recibe SIEMPRE, aunque el push no llegue, y por cualquier canal (D-15, Pablo 2026-12-03: la bandeja es
     * el historial completo, salga el aviso por correo, push o ambos).
     *
     * <p>Es la regla del shell movil y tambien la del backend: un aviso que solo
     * existio como push es un aviso que se perdio si el telefono estaba apagado.
     */
    public UUID guardarEnBandeja(
            DSLContext dsl, UUID usuarioId, UUID notificacionId, String titulo, String resumen, String urlAccion) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("notificaciones", "bandeja_entrada")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("notificacion_id", UUID.class), notificacionId)
                .set(DSL.field("titulo", String.class), titulo)
                .set(DSL.field("resumen", String.class), resumen)
                .set(DSL.field("url_accion", String.class), urlAccion)
                .set(DSL.field("leida", Boolean.class), false)
                .set(DSL.field("archivada", Boolean.class), false)
                .execute();
        return id;
    }

    /**
     * D-15: si el destinatario ya tiene en su bandeja un aviso de este hecho (una notificacion cuya clave empieza con
     * {@code prefijo}), por cualquier canal. Asi un hecho que sale por {@code IN_APP} y por un externo, o por un
     * respaldo, deja UNA sola fila. {@code startsWith} escapa los comodines de {@code LIKE} del prefijo.
     */
    public boolean hayBandejaDelHecho(DSLContext dsl, UUID usuarioId, String prefijo) {
        return dsl.fetchExists(dsl.selectOne()
                .from(DSL.table(DSL.name("notificaciones", "bandeja_entrada")).as("b"))
                .join(DSL.table(DSL.name("notificaciones", "notificacion")).as("n"))
                .on(DSL.field(DSL.name("n", "id"), UUID.class)
                        .eq(DSL.field(DSL.name("b", "notificacion_id"), UUID.class)))
                .where(DSL.field(DSL.name("b", "usuario_id"), UUID.class).eq(usuarioId))
                .and(DSL.field(DSL.name("n", "clave_deduplicacion"), String.class)
                        .startsWith(prefijo)));
    }

    /** Cuando quedo en la bandeja de esa persona el ultimo aviso de ese hecho; vacio si no quedo ninguno. */
    public Optional<OffsetDateTime> guardadoEn(DSLContext dsl, UUID usuarioId, String prefijo) {
        return dsl.fetchOptional(
                        """
                        SELECT n.creada_en FROM notificaciones.bandeja_entrada b
                          JOIN notificaciones.notificacion n ON n.id = b.notificacion_id
                         WHERE b.usuario_id = ? AND starts_with(n.clave_deduplicacion, ?)
                         ORDER BY n.creada_en DESC LIMIT 1
                        """,
                        usuarioId,
                        prefijo)
                .map(f -> f.get(0, OffsetDateTime.class));
    }

    /** El canal verificado del destinatario, o vacio si no lo tiene. */
    public Optional<CanalDestino> canalVerificado(DSLContext dsl, UUID usuarioId, Canal canal) {
        Record fila = dsl.select(DSL.field("id", UUID.class), DSL.field("identificador", String.class))
                .from(DSL.table(DSL.name("notificaciones", "canal_vinculado")))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("tipo").eq(canal.name()))
                .and(DSL.field("verificado", Boolean.class).isTrue())
                .and(DSL.field("estado").eq("ACTIVO"))
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new CanalDestino(f.get("id", UUID.class), f.get("identificador", String.class)));
    }

    /** El evento notificable y su politica: categoria, prioridad y si es obligatorio. */
    public Optional<Evento> evento(DSLContext dsl, UUID eventoId) {
        Record fila = dsl.select(
                        DSL.field("tipo", String.class),
                        DSL.field("categoria", String.class),
                        DSL.field("prioridad", String.class),
                        DSL.field("es_obligatorio", Boolean.class),
                        DSL.field("ventana_deduplicacion_min", Short.class),
                        DSL.field("canales_permitidos", String.class),
                        DSL.field("cadena_respaldo", String.class))
                .from(DSL.table(DSL.name("notificaciones", "evento_notificable")))
                .where(DSL.field("id", UUID.class).eq(eventoId))
                .and(DSL.field("activo", Boolean.class).isTrue())
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new Evento(
                        f.get("tipo", String.class),
                        f.get("categoria", String.class),
                        f.get("prioridad", String.class),
                        f.get("es_obligatorio", Boolean.class),
                        f.get("ventana_deduplicacion_min", Short.class),
                        lista(f.get("canales_permitidos", String.class), ","),
                        lista(f.get("cadena_respaldo", String.class), ">")));
    }

    /** {@code "IN_APP,PUSH,CORREO"} o {@code "PUSH>CORREO"} como lista, en orden; vacia si la columna esta vacia. */
    private static List<String> lista(String valor, String separador) {
        if (valor == null || valor.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(valor.split(java.util.regex.Pattern.quote(separador)))
                .map(String::trim)
                .filter(x -> !x.isEmpty())
                .toList();
    }

    /**
     * R12-06: ¿ya se vio el cobro de este pago? Marca propia en {@code evento_consumido} (el pago como id, este
     * consumidor como dueño): distingue «el cobro no llego todavia» de «llego y no correspondia avisar».
     */
    public boolean pagoVisto(DSLContext dsl, UUID pagoId, String marca) {
        return dsl.fetchExists(dsl.selectOne()
                .from(DSL.table(DSL.name("notificaciones", "evento_consumido")))
                .where(DSL.field("id_evento", UUID.class).eq(pagoId))
                .and(DSL.field("consumidor", String.class).eq(marca)));
    }

    /** Un hecho de ese pago a la vez, hasta el fin de la transaccion: lo que se lea despues ya ve lo que el otro confirmo. */
    public void turnoDelPago(DSLContext dsl, UUID pagoId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "aviso-del-pago:" + pagoId);
    }

    /** De quien es el hecho de esas claves de deduplicacion; vacio si no se preparo ningun aviso. */
    public Optional<UUID> usuarioDelHecho(DSLContext dsl, String prefijo) {
        return Optional.ofNullable(dsl.select(DSL.field("usuario_id", UUID.class))
                .from(DSL.table(DSL.name("notificaciones", "notificacion")))
                .where(DSL.field("clave_deduplicacion", String.class).startsWith(prefijo))
                .limit(1)
                .fetchOne(0, UUID.class));
    }

    /** El evento notificable activo de ese tipo del catalogo (por ejemplo {@code APORTE_ACREDITADO}). */
    public Optional<UUID> eventoPorTipo(DSLContext dsl, String tipo) {
        return Optional.ofNullable(dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("notificaciones", "evento_notificable")))
                .where(DSL.field("tipo").eq(tipo))
                .and(DSL.field("activo", Boolean.class).isTrue())
                .fetchOne(DSL.field("id", UUID.class)));
    }

    /**
     * Las notificaciones {@code CREADA} de un hecho (las claves que empiezan con {@code prefijo}), bloqueadas.
     *
     * <p>{@code FOR UPDATE}: dos replicas que confirman el mismo hecho no materializan dos veces el mismo aviso; la
     * segunda espera y despues ya no las ve en {@code CREADA}.
     */
    public List<Pendiente> pendientesDe(DSLContext dsl, String prefijo) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("evento_id", UUID.class),
                        DSL.field("clave_deduplicacion", String.class),
                        DSL.field("contexto", JSONB.class))
                .from(DSL.table(DSL.name("notificaciones", "notificacion")))
                .where(DSL.field("clave_deduplicacion", String.class).like(prefijo + "%"))
                .and(DSL.field("estado").eq("CREADA"))
                .orderBy(DSL.field("clave_deduplicacion"))
                .forUpdate()
                .fetch(f -> new Pendiente(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("evento_id", UUID.class),
                        f.get("clave_deduplicacion", String.class),
                        f.get("contexto", JSONB.class).data()));
    }

    /**
     * R12-15: el canal externo del hecho que ya salio o esta en curso ({@code EN_COLA}, {@code PROGRAMADA},
     * {@code ENVIADA}, {@code ENTREGADA}, {@code LEIDA}), si hay uno. Mientras haya, los demas externos son respaldo en
     * espera. Solo los avisos preparados guardan el canal en {@code contexto}.
     */
    public Optional<String> externoEnCurso(DSLContext dsl, String prefijo) {
        var canal = DSL.field("contexto->>'canal'", String.class);
        return dsl.select(canal)
                .from(DSL.table(DSL.name("notificaciones", "notificacion")))
                .where(DSL.field("clave_deduplicacion", String.class).like(prefijo + "%"))
                .and(DSL.field("estado").in("EN_COLA", "PROGRAMADA", "ENVIADA", "ENTREGADA", "LEIDA"))
                .and(canal.isNotNull())
                .and(canal.ne("IN_APP"))
                .orderBy(DSL.field("clave_deduplicacion"))
                .limit(1)
                .fetchOptional(canal);
    }

    /** R12-15: la notificacion de un envio y su clave de deduplicacion (para hallar el hecho). */
    public Optional<DeEnvio> deEnvio(DSLContext dsl, UUID envioId) {
        return dsl.select(
                        DSL.field("n.id", UUID.class),
                        DSL.field("n.clave_deduplicacion", String.class),
                        DSL.field("n.correlation_id", UUID.class))
                .from(DSL.table(DSL.name("notificaciones", "envio_notificacion"))
                        .as("e"))
                .join(DSL.table(DSL.name("notificaciones", "notificacion")).as("n"))
                .on(DSL.field("n.id").eq(DSL.field("e.notificacion_id")))
                .where(DSL.field("e.id", UUID.class).eq(envioId))
                .fetchOptional(f -> new DeEnvio(f.value1(), f.value2(), f.value3()));
    }

    /** @param correlationId la traza del hecho que origino la notificacion (R12-21b); puede faltar en filas viejas. */
    public record DeEnvio(UUID notificacionId, String clave, UUID correlationId) {}

    /** Cuantas notificaciones tiene un hecho, en cualquier estado. */
    public int cuantasDe(DSLContext dsl, String prefijo) {
        return dsl.fetchCount(
                DSL.table(DSL.name("notificaciones", "notificacion")),
                DSL.field("clave_deduplicacion", String.class).like(prefijo + "%"));
    }

    /**
     * Cambia el estado SOLO si sigue en {@code desde}: la precondicion va en la escritura (regla 96.3.2).
     *
     * @return {@code false} si otro ya la movio.
     */
    public boolean pasar(DSLContext dsl, UUID id, String desde, String hasta, OffsetDateTime programadaPara) {
        return dsl.update(DSL.table(DSL.name("notificaciones", "notificacion")))
                        .set(DSL.field("estado", String.class), hasta)
                        .set(DSL.field("programada_para", OffsetDateTime.class), programadaPara)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado").eq(desde))
                        .execute()
                == 1;
    }

    /** Una notificacion del hecho a la espera de confirmacion, con lo que se guardo para materializarla. */
    public record Pendiente(UUID id, UUID usuarioId, UUID eventoId, String clave, String contextoJson) {}

    public record Registro(UUID id, boolean esNueva) {}

    public record CanalDestino(UUID id, String identificador) {}

    /**
     * @param tipo el codigo del hecho en el catalogo ({@code APORTE_ACREDITADO}).
     * @param canalesPermitidos los canales por los que este evento PUEDE salir (catalogo, en orden).
     * @param cadenaRespaldo el orden de los canales externos: sale por el primero que se pueda; los demas son respaldo.
     */
    public record Evento(
            String tipo,
            String categoria,
            String prioridad,
            boolean esObligatorio,
            short ventanaDedupeMin,
            List<String> canalesPermitidos,
            List<String> cadenaRespaldo) {}
}
