package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.RetiroPendiente;
import bo.aportaya.nucleofinanciero.dominio.RetiroPendiente.Cursor;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Los retiros sin terminar, de personas y de negocios, para Tesoreria. Sin nombres, cuentas ni destino. */
@Component
public class RetirosPendientesRepositorio {

    /** Del que mas espera al mas nuevo, con desempate por id. */
    public List<RetiroPendiente> listar(DSLContext dsl, Optional<Cursor> despuesDe, int limite) {
        var desde = despuesDe.map(Cursor::solicitadoEn).orElse(null);
        return dsl.fetch(
                        """
                        SELECT o.id, c.tipo = 'SOCIO_COMERCIAL' AS de_negocio, o.estado, o.monto_neto, o.moneda,
                               o.solicitada_en, o.ventana_enfriamiento_hasta,
                               o.liberacion_propuesta_por, o.liberada_por
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.estado IN ('AUTORIZADA', 'EN_PROCESO')
                           AND (?::timestamptz IS NULL OR (o.solicitada_en, o.id) > (?::timestamptz, ?::uuid))
                         ORDER BY o.solicitada_en, o.id
                         LIMIT ?
                        """,
                        desde,
                        desde,
                        despuesDe.map(Cursor::ordenId).orElse(null),
                        limite)
                .map(RetirosPendientesRepositorio::fila);
    }

    /** Esas ordenes, bloqueadas en orden fijo para que dos liberaciones a la vez no se crucen. */
    public List<Firmado> bloquear(DSLContext dsl, List<UUID> ordenes) {
        return dsl.fetch(
                        """
                        SELECT o.id, c.tipo = 'SOCIO_COMERCIAL' AS de_negocio, o.estado, o.monto_neto, o.moneda,
                               o.solicitada_en, o.ventana_enfriamiento_hasta,
                               o.liberacion_propuesta_por, o.liberada_por, o.solicitada_por, c.socio_comercial_id
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.id = ANY (?)
                         ORDER BY o.id
                           FOR UPDATE OF o
                        """,
                        (Object) ordenes.toArray(UUID[]::new))
                .map(f -> new Firmado(
                        fila(f),
                        Optional.ofNullable(f.get("liberacion_propuesta_por", UUID.class)),
                        Optional.ofNullable(f.get("solicitada_por", UUID.class)),
                        Optional.ofNullable(f.get("socio_comercial_id", UUID.class))));
    }

    /** El titular de la cuenta de cobro, solo de un negocio y mientras el retiro espera firma. */
    public Optional<Titular> titularPorFirmar(DSLContext dsl, UUID orden) {
        return dsl.fetchOptional(
                        """
                        SELECT i.titular_nombre, o.solicitada_por
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                          JOIN nucleo_financiero.instrumento_fondeo i ON i.id = o.instrumento_destino_id
                         WHERE o.id = ? AND c.tipo = 'SOCIO_COMERCIAL'
                           AND o.estado = 'AUTORIZADA' AND o.liberada_por IS NULL
                        """,
                        orden)
                .map(f -> new Titular(f.get("titular_nombre", String.class), f.get("solicitada_por", UUID.class)));
    }

    /** @param pedidoPor quien lo pidio: es la persona afectada del rastro (la cuenta de un negocio no tiene usuario). */
    public record Titular(String nombre, UUID pedidoPor) {}

    /** La primera firma. La precondicion va en la escritura: solo si nadie la propuso y todavia no salio. */
    public int proponer(DSLContext dsl, UUID orden, UUID actor) {
        return dsl.execute(
                """
                UPDATE nucleo_financiero.orden_retiro
                   SET liberacion_propuesta_por = ?, liberacion_propuesta_en = now()
                 WHERE id = ? AND estado = 'AUTORIZADA' AND liberacion_propuesta_por IS NULL
                """,
                actor,
                orden);
    }

    /** Quien la propuso tiene parte en el negocio: hay que proponerla de nuevo. Una ya liberada no se toca. */
    public int retirarPropuesta(DSLContext dsl, UUID orden, UUID propuestaPor) {
        return dsl.execute(
                """
                UPDATE nucleo_financiero.orden_retiro
                   SET liberacion_propuesta_por = NULL, liberacion_propuesta_en = NULL
                 WHERE id = ? AND estado = 'AUTORIZADA' AND liberada_por IS NULL AND liberacion_propuesta_por = ?
                """,
                orden,
                propuestaPor);
    }

    /** La segunda, de otra persona. */
    public int liberar(DSLContext dsl, UUID orden, UUID actor) {
        return dsl.execute(
                """
                UPDATE nucleo_financiero.orden_retiro
                   SET liberada_por = ?, liberada_en = now()
                 WHERE id = ? AND estado = 'AUTORIZADA' AND liberada_por IS NULL AND liberacion_propuesta_por <> ?
                """,
                actor,
                orden,
                actor);
    }

    /** @param propuestaPor quien puso la primera firma. */
    public record Firmado(
            RetiroPendiente retiro, Optional<UUID> propuestaPor, Optional<UUID> pedidoPor, Optional<UUID> negocio) {}

    private static RetiroPendiente fila(Record f) {
        return new RetiroPendiente(
                f.get("id", UUID.class),
                f.get("de_negocio", Boolean.class),
                f.get("estado", String.class),
                Dinero.de(
                        f.get("monto_neto", BigDecimal.class),
                        Moneda.valueOf(f.get("moneda", String.class).strip())),
                f.get("solicitada_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("ventana_enfriamiento_hasta", OffsetDateTime.class)),
                Optional.ofNullable(f.get("liberacion_propuesta_por", UUID.class)),
                f.get("liberada_por", UUID.class) != null);
    }
}
