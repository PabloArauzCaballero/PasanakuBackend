package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.Canal;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code envio_notificacion}, {@code cola_envio} y {@code cola_muerta}. */
@Component
public class EnvioRepositorio {

    public UUID encolar(
            DSLContext dsl,
            UUID notificacionId,
            UUID proveedorId,
            UUID versionPlantillaId,
            Optional<UUID> canalVinculadoId,
            Canal canal,
            String destinatario,
            String claveIdempotencia,
            String contenido,
            int orden,
            int maxIntentos,
            BigDecimal costo,
            String moneda,
            OffsetDateTime ahora) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("notificacion_id", UUID.class), notificacionId)
                .set(DSL.field("proveedor_id", UUID.class), proveedorId)
                .set(DSL.field("version_plantilla_id", UUID.class), versionPlantillaId)
                .set(DSL.field("canal_vinculado_id", UUID.class), canalVinculadoId.orElse(null))
                .set(DSL.field("canal", String.class), canal.name())
                .set(DSL.field("destinatario", String.class), destinatario)
                .set(DSL.field("clave_idempotencia", String.class), claveIdempotencia)
                .set(DSL.field("encolado_en", OffsetDateTime.class), ahora)
                .set(DSL.field("contenido_enviado", String.class), contenido)
                .set(DSL.field("estado", String.class), "PENDIENTE")
                .set(DSL.field("orden", Short.class), (short) orden)
                .set(DSL.field("intentos", Short.class), (short) 0)
                .set(DSL.field("max_intentos", Short.class), (short) maxIntentos)
                .set(DSL.field("costo", BigDecimal.class), costo)
                .set(DSL.field("moneda", String.class), moneda)
                .execute();
        return id;
    }

    /**
     * ¿Ya se proceso ese envio con esa clave? R-NOT-01.
     *
     * <p>No es una falla: es la red haciendo lo que hace. Se responde lo mismo que la
     * primera vez en vez de mandar el mensaje otra vez.
     */
    public Optional<UUID> porClaveIdempotencia(DSLContext dsl, String clave) {
        return Optional.ofNullable(dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                .where(DSL.field("clave_idempotencia").eq(clave))
                .fetchOne(DSL.field("id", UUID.class)));
    }

    public void ponerEnCola(DSLContext dsl, UUID envioId, String particion, OffsetDateTime disponibleEn) {
        dsl.insertInto(DSL.table(DSL.name("notificaciones", "cola_envio")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("envio_id", UUID.class), envioId)
                .set(DSL.field("particion", String.class), particion)
                .set(DSL.field("disponible_en", OffsetDateTime.class), disponibleEn)
                .set(DSL.field("intentos", Short.class), (short) 0)
                .execute();
    }

    /**
     * Toma un lote de la cola con {@code FOR UPDATE SKIP LOCKED}.
     *
     * <p>Sin {@code SKIP LOCKED}, dos replicas se bloquean entre si y el despacho
     * pasa a ser secuencial aunque haya diez procesos. Con el, cada replica se lleva
     * lo que nadie tomo y **el mismo mensaje no sale dos veces**.
     */
    public List<EnCola> tomar(DSLContext dsl, String particion, OffsetDateTime ahora, int cuantos) {
        return dsl.select(
                        DSL.field("c.id", UUID.class).as("cola_id"),
                        DSL.field("c.envio_id", UUID.class).as("envio_id"),
                        DSL.field("c.intentos", Short.class).as("intentos"),
                        DSL.field("e.canal", String.class).as("canal"),
                        DSL.field("e.destinatario", String.class).as("destinatario"),
                        DSL.field("e.max_intentos", Short.class).as("max_intentos"),
                        DSL.field("e.clave_idempotencia", String.class).as("clave_idempotencia"))
                .from(DSL.table(DSL.name("notificaciones", "cola_envio")).as("c"))
                .join(DSL.table(DSL.name("notificaciones", "envio_notificacion"))
                        .as("e"))
                .on(DSL.field("c.envio_id", UUID.class).eq(DSL.field("e.id", UUID.class)))
                .where(DSL.field("c.particion").eq(particion))
                .and(DSL.field("c.disponible_en", OffsetDateTime.class).le(ahora))
                .and(DSL.field("c.bloqueada_hasta")
                        .isNull()
                        .or(DSL.field("c.bloqueada_hasta", OffsetDateTime.class).lt(ahora)))
                .orderBy(DSL.field("c.disponible_en").asc())
                .limit(cuantos)
                .forUpdate()
                .skipLocked()
                .fetch(fila -> new EnCola(
                        fila.get("cola_id", UUID.class),
                        fila.get("envio_id", UUID.class),
                        fila.get("intentos", Short.class),
                        Canal.valueOf(fila.get("canal", String.class)),
                        fila.get("destinatario", String.class),
                        fila.get("max_intentos", Short.class),
                        fila.get("clave_idempotencia", String.class)));
    }

    /**
     * Reserva el lote recien tomado: {@code bloqueada_hasta = reservaDelLote}, en la misma transaccion corta que lo
     * tomo (CU-83 paso 2). No cuenta intentos: el intento se cuenta envio por envio, al reclamarlo justo antes de
     * mandarlo ({@link #reclamar}). Asi un envio que el lote no llego a procesar no gasta intentos (R9-07).
     *
     * <p>{@code reservaDelLote} es tambien la MARCA del lote: {@link #reclamar} solo toma el envio si sigue teniendo
     * exactamente ese valor, es decir, si ninguna otra replica lo retomo cuando la reserva vencio (R9-09). Se pasa
     * truncada a microsegundos, que es la precision de {@code timestamptz}, para que la igualdad sea exacta.
     */
    public void reservarLote(DSLContext dsl, Collection<UUID> colaIds, OffsetDateTime reservaDelLote) {
        if (colaIds.isEmpty()) {
            return;
        }
        dsl.update(DSL.table(DSL.name("notificaciones", "cola_envio")))
                .set(DSL.field("bloqueada_hasta", OffsetDateTime.class), reservaDelLote)
                .where(DSL.field("id", UUID.class).in(colaIds))
                .execute();
    }

    /**
     * Reclama UN envio del lote justo antes de mandarlo: {@code intentos + 1} y una reserva propia hasta {@code hasta}
     * (que cubre el tiempo maximo del proveedor). La condicion va en la escritura (regla 96.3.2): si el envio ya no
     * tiene la marca del lote —otra replica lo tomo porque la reserva vencio—, no se toca y no se manda.
     *
     * @return los intentos con este incluido, o vacio si el envio ya no es de este lote
     */
    public Optional<Short> reclamar(DSLContext dsl, UUID colaId, OffsetDateTime reservaDelLote, OffsetDateTime hasta) {
        return dsl.update(DSL.table(DSL.name("notificaciones", "cola_envio")))
                .set(
                        DSL.field("intentos", Short.class),
                        DSL.field("intentos", Short.class).plus(1))
                .set(DSL.field("bloqueada_hasta", OffsetDateTime.class), hasta)
                .where(DSL.field("id", UUID.class).eq(colaId))
                .and(DSL.field("bloqueada_hasta", OffsetDateTime.class).eq(reservaDelLote))
                .returning(DSL.field("intentos", Short.class))
                .fetchOptional()
                .map(fila -> fila.get("intentos", Short.class));
    }

    /**
     * Envios atascados (R9-10): reclamados mas veces que su maximo y todavia en la cola viva. Solo pasa cuando ni la
     * cola muerta los acepta; no se vuelven a mandar, pero alguien tiene que mirarlos.
     */
    public int contarAtascados(DSLContext dsl) {
        return dsl.fetchCount(DSL.selectOne()
                .from(DSL.table(DSL.name("notificaciones", "cola_envio")).as("c"))
                .join(DSL.table(DSL.name("notificaciones", "envio_notificacion"))
                        .as("e"))
                .on(DSL.field("c.envio_id", UUID.class).eq(DSL.field("e.id", UUID.class)))
                .where(DSL.field("c.intentos", Short.class).gt(DSL.field("e.max_intentos", Short.class))));
    }

    /**
     * Devuelve el envio a la cola sin tocar {@code envio_notificacion}: es lo que se puede hacer cuando registrar el
     * resultado fallo, sea cual sea la causa. El intento ya esta contado (ver {@link #reclamar}).
     */
    public void liberar(DSLContext dsl, UUID colaId, OffsetDateTime disponibleEn) {
        dsl.update(DSL.table(DSL.name("notificaciones", "cola_envio")))
                .set(DSL.field("disponible_en", OffsetDateTime.class), disponibleEn)
                .setNull(DSL.field("bloqueada_hasta"))
                .where(DSL.field("id", UUID.class).eq(colaId))
                .execute();
    }

    /** Vuelve a la cola a esperar lugar. No gasta el intento que conto {@link #reclamar}: no se llego a mandar nada. */
    public void postergar(DSLContext dsl, UUID colaId, UUID envioId, OffsetDateTime hasta, String motivo) {
        dsl.execute(
                """
                UPDATE notificaciones.cola_envio
                   SET intentos = greatest(intentos - 1, 0), disponible_en = ?::timestamptz, bloqueada_hasta = NULL
                 WHERE id = ?
                """,
                hasta,
                colaId);
        dsl.execute(
                "UPDATE notificaciones.envio_notificacion SET codigo_error = ?, proximo_reintento_en = ?::timestamptz WHERE id = ?",
                motivo,
                hasta,
                envioId);
    }

    public void marcarEnviado(DSLContext dsl, UUID envioId, String idMensajeProveedor, OffsetDateTime momento) {
        dsl.update(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                .set(DSL.field("estado", String.class), "ENVIADO")
                .set(DSL.field("id_mensaje_proveedor", String.class), idMensajeProveedor)
                .set(DSL.field("enviado_en", OffsetDateTime.class), momento)
                .set(
                        DSL.field("intentos", Short.class),
                        DSL.field("intentos", Short.class).plus(1))
                .where(DSL.field("id", UUID.class).eq(envioId))
                .execute();
    }

    public void reprogramar(DSLContext dsl, UUID colaId, UUID envioId, OffsetDateTime proximoIntento, String error) {
        // El intento de la cola ya lo conto el reclamo: aca solo se reprograma y se suelta.
        liberar(dsl, colaId, proximoIntento);
        dsl.update(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                .set(DSL.field("codigo_error", String.class), error)
                .set(DSL.field("proximo_reintento_en", OffsetDateTime.class), proximoIntento)
                .set(
                        DSL.field("intentos", Short.class),
                        DSL.field("intentos", Short.class).plus(1))
                .where(DSL.field("id", UUID.class).eq(envioId))
                .execute();
    }

    /** Agotados los reintentos: sale de la cola viva y queda para que alguien lo mire. */
    public void aColaMuerta(
            DSLContext dsl, UUID colaId, UUID envioId, String motivo, String payloadJson, OffsetDateTime momento) {
        dsl.deleteFrom(DSL.table(DSL.name("notificaciones", "cola_envio")))
                .where(DSL.field("id", UUID.class).eq(colaId))
                .execute();
        // El estado FALLIDO del envio va en un punto de guardado: si justo esa fila es la que no se puede escribir
        // (el caso que lo trajo hasta aca), el envio igual sale de la cola viva y queda en cola muerta. Sin esto,
        // un envio «veneno» volvia a la cola para siempre (R9-02).
        dsl.execute("SAVEPOINT cola_muerta_estado");
        try {
            dsl.update(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                    .set(DSL.field("estado", String.class), "FALLIDO")
                    .set(DSL.field("codigo_error", String.class), motivo)
                    .where(DSL.field("id", UUID.class).eq(envioId))
                    .execute();
            dsl.execute("RELEASE SAVEPOINT cola_muerta_estado");
        } catch (RuntimeException noSePudoMarcar) {
            // RuntimeException y no la de jOOQ: con el traductor de Spring llega como otra clase.
            dsl.execute("ROLLBACK TO SAVEPOINT cola_muerta_estado");
        }
        dsl.insertInto(DSL.table(DSL.name("notificaciones", "cola_muerta")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("envio_id", UUID.class), envioId)
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("payload", JSONB.class), JSONB.valueOf(payloadJson))
                .set(DSL.field("fecha", OffsetDateTime.class), momento)
                .execute();
    }

    public void sacarDeLaCola(DSLContext dsl, UUID colaId) {
        dsl.deleteFrom(DSL.table(DSL.name("notificaciones", "cola_envio")))
                .where(DSL.field("id", UUID.class).eq(colaId))
                .execute();
    }

    public Optional<Estado> estadoDe(DSLContext dsl, UUID envioId) {
        Record fila = dsl.select(
                        DSL.field("estado", String.class),
                        DSL.field("intentos", Short.class),
                        DSL.field("costo", BigDecimal.class))
                .from(DSL.table(DSL.name("notificaciones", "envio_notificacion")))
                .where(DSL.field("id", UUID.class).eq(envioId))
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new Estado(
                        f.get("estado", String.class),
                        f.get("intentos", Short.class),
                        f.get("costo", BigDecimal.class)));
    }

    /** Lo tomado de la cola; {@code intentos} es el valor ANTES de la reserva. */
    public record EnCola(
            UUID colaId,
            UUID envioId,
            short intentos,
            Canal canal,
            String destinatario,
            short maxIntentos,
            String claveIdempotencia) {}

    public record Estado(String estado, short intentos, BigDecimal costo) {}
}
