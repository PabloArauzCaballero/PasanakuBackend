package bo.aportaya.aportes.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code aportes.webhook_pasarela}: append-only una vez firmado (invariante 7), particionada por mes de
 * {@code recibido_en} (F1.L1.M16, retencion de 24 meses sin DELETE). La idempotencia (proveedor + clave) es GLOBAL entre
 * meses y la ampara {@code aportes.webhook_clave}, sin particionar: un UNIQUE de una tabla particionada tendria que
 * incluir {@code recibido_en} y el mismo aviso reenviado en otro mes entraria.
 *
 * <p>El INSERT solo ocurre con la firma YA verificada — nunca se persiste (ni
 * siquiera para auditar) un intento con firma invalida, siguiendo al pie la regla de
 * {@code payments-qr-integration} §4.1: "Firma invalida ⇒ 401 y nada mas". El
 * registro no se borra nunca; {@code estado}/{@code procesado_en}/{@code pago_id} se
 * actualizan una sola vez, al terminar de procesar ese mismo evento.
 */
@Component
public class WebhookRepositorio {

    /**
     * El resultado del aviso, del historial (la fila del aviso no se toca, R-BIL-36); en las filas de antes, que se
     * actualizaban en el lugar, el de la propia fila. {@code w} es el alias de {@code webhook_pasarela}.
     */
    public static final String ESTADO_VIGENTE =
            """
            COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_webhook h WHERE h.webhook_id = w.id \
            ORDER BY h.fecha_hora DESC LIMIT 1), w.estado)""";

    public static final String PAGO_VIGENTE =
            """
            COALESCE((SELECT h.pago_id FROM aportes.historial_estado_webhook h WHERE h.webhook_id = w.id \
            ORDER BY h.fecha_hora DESC LIMIT 1), w.pago_id)""";

    public static final String PROCESADO_EN =
            """
            COALESCE((SELECT h.fecha_hora FROM aportes.historial_estado_webhook h WHERE h.webhook_id = w.id \
            ORDER BY h.fecha_hora DESC LIMIT 1), w.procesado_en)""";

    public static final String INTENTOS =
            """
            (w.intentos_procesamiento + (SELECT count(*) FROM aportes.historial_estado_webhook h \
            WHERE h.webhook_id = w.id))::int""";

    /** La MISMA identidad que ampara {@code webhook_clave} (PK proveedor + clave): nunca la clave sola. */
    public Optional<Registro> porClaveDeEvento(DSLContext dsl, UUID proveedorId, String clave) {
        Record fila = dsl.fetchOne(
                """
                SELECT w.id, %s AS estado, %s AS pago_id
                  FROM aportes.webhook_clave c
                  JOIN aportes.webhook_pasarela w ON w.id = c.webhook_id AND w.recibido_en = c.recibido_en
                 WHERE c.proveedor_id = ?::uuid AND c.clave_idempotencia = ?
                """
                        .formatted(ESTADO_VIGENTE, PAGO_VIGENTE),
                proveedorId.toString(),
                clave);
        return Optional.ofNullable(fila)
                .map(f -> new Registro(
                        f.get("id", UUID.class), f.get("estado", String.class), f.get("pago_id", UUID.class)));
    }

    /**
     * Guarda el aviso. La clave de idempotencia se RESERVA primero en {@code webhook_clave} ({@code ON CONFLICT DO
     * NOTHING}): si otra transaccion ya la tiene (o la tuvo en cualquier mes), devuelve vacio y NO inserta nada: es un
     * duplicado. Reservar antes de insertar evita el choque que abortaria la transaccion, y entre un SELECT previo y el
     * INSERT no entra nadie: la PK de la clave espera a la transaccion que la tomo primero.
     */
    public Optional<UUID> registrar(
            DSLContext dsl,
            UUID proveedorId,
            String evento,
            String payloadCrudoJson,
            String firma,
            String claveIdempotencia,
            OffsetDateTime recibidoEn) {
        UUID id = UUID.randomUUID();
        int reservada = dsl.execute(
                """
                INSERT INTO aportes.webhook_clave (proveedor_id, clave_idempotencia, webhook_id, recibido_en)
                VALUES (?::uuid, ?, ?::uuid, ?::timestamptz)
                ON CONFLICT (proveedor_id, clave_idempotencia) DO NOTHING
                """,
                proveedorId.toString(),
                claveIdempotencia,
                id.toString(),
                recibidoEn.toString());
        if (reservada == 0) {
            return Optional.empty();
        }
        dsl.insertInto(DSL.table(DSL.name("aportes", "webhook_pasarela")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("proveedor_id", UUID.class), proveedorId)
                .set(DSL.field("evento", String.class), evento)
                .set(DSL.field("payload_crudo", JSONB.class), JSONB.valueOf(payloadCrudoJson))
                .set(DSL.field("firma", String.class), firma)
                .set(DSL.field("firma_valida", Boolean.class), true)
                .set(DSL.field("recibido_en", OffsetDateTime.class), recibidoEn)
                .set(DSL.field("estado", String.class), "RECIBIDO")
                .set(DSL.field("clave_idempotencia", String.class), claveIdempotencia)
                .execute();
        return Optional.of(id);
    }

    /**
     * Cierra el procesamiento UNA vez: PROCESADO, DESCARTADO o FALLIDO. El resultado se AGREGA al historial y el aviso
     * en crudo no se toca (R-BIL-36); {@code uq_historial_estado_webhook_salida} deja salir de RECIBIDO una sola vez.
     */
    public void marcarProcesado(
            DSLContext dsl, UUID webhookId, String estado, String error, UUID pagoId, OffsetDateTime procesadoEn) {
        dsl.execute(
                """
                INSERT INTO aportes.historial_estado_webhook
                    (id, webhook_id, estado_anterior, estado_nuevo, error_procesamiento, pago_id, fecha_hora)
                VALUES (?::uuid, ?::uuid, 'RECIBIDO', ?, ?, ?::uuid, ?::timestamptz)
                ON CONFLICT (webhook_id, estado_anterior) DO NOTHING
                """,
                UUID.randomUUID().toString(),
                webhookId.toString(),
                estado,
                error,
                pagoId == null ? null : pagoId.toString(),
                procesadoEn.toString());
    }

    public record Registro(UUID id, String estado, UUID pagoId) {}
}
