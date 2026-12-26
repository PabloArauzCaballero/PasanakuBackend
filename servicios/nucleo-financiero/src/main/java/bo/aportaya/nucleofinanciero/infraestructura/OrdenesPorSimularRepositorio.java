package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.OrdenPorSimular;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * Las ordenes que un operador puede terminar en un ambiente de prueba. Solo lee: el dinero lo mueven los flujos de siempre.
 * Las que hoy no podrian terminar (recarga vencida o sin QR de prueba, retiro todavia en enfriamiento) no se listan.
 */
@Component
public class OrdenesPorSimularRepositorio {

    /** De la mas nueva a la mas antigua: quien prueba busca la que acaba de pedir. Desempate por id. */
    public List<OrdenPorSimular> recargas(
            DSLContext dsl, OffsetDateTime ahora, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        """
                        SELECT o.id, o.estado, o.monto_bruto AS monto, o.moneda, o.solicitada_en, c.usuario_id AS titular,
                               NULL::uuid AS pedida_por
                          FROM nucleo_financiero.orden_recarga o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.estado = 'PENDIENTE' AND o.qr_origen = 'PRUEBA'
                           AND (o.expira_en IS NULL OR o.expira_en > ?::timestamptz)
                           AND (?::timestamptz IS NULL OR (o.solicitada_en, o.id) < (?::timestamptz, ?::uuid))
                         ORDER BY o.solicitada_en DESC, o.id DESC
                         LIMIT ?
                        """,
                        ahora,
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(OrdenesPorSimularRepositorio::orden);
    }

    public List<OrdenPorSimular> retiros(
            DSLContext dsl, OffsetDateTime ahora, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return dsl.fetch(
                        """
                        SELECT o.id, o.estado, o.monto_neto AS monto, o.moneda, o.solicitada_en, c.usuario_id AS titular,
                               o.solicitada_por AS pedida_por
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE (o.estado = 'EN_PROCESO' OR (o.estado = 'AUTORIZADA'
                                AND (o.ventana_enfriamiento_hasta IS NULL OR o.ventana_enfriamiento_hasta <= ?::timestamptz)))
                           AND (?::timestamptz IS NULL OR (o.solicitada_en, o.id) < (?::timestamptz, ?::uuid))
                         ORDER BY o.solicitada_en DESC, o.id DESC
                         LIMIT ?
                        """,
                        ahora,
                        antesDe,
                        antesDe,
                        antesDeId,
                        limite)
                .map(OrdenesPorSimularRepositorio::orden);
    }

    public Optional<OrdenPorSimular> recarga(DSLContext dsl, UUID ordenId) {
        return dsl.fetchOptional(
                        """
                        SELECT o.id, o.estado, o.monto_bruto AS monto, o.moneda, o.solicitada_en, c.usuario_id AS titular,
                               NULL::uuid AS pedida_por
                          FROM nucleo_financiero.orden_recarga o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.id = ?
                        """,
                        ordenId)
                .map(OrdenesPorSimularRepositorio::orden);
    }

    public Optional<OrdenPorSimular> retiro(DSLContext dsl, UUID ordenId) {
        return dsl.fetchOptional(
                        """
                        SELECT o.id, o.estado, o.monto_neto AS monto, o.moneda, o.solicitada_en, c.usuario_id AS titular,
                               o.solicitada_por AS pedida_por
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.id = ?
                        """,
                        ordenId)
                .map(OrdenesPorSimularRepositorio::orden);
    }

    /** El negocio de la billetera de ese retiro; vacio si es de una persona o si no existe. */
    public Optional<UUID> negocioDelRetiro(DSLContext dsl, UUID ordenId) {
        return dsl.fetchOptional(
                        """
                        SELECT c.socio_comercial_id
                          FROM nucleo_financiero.orden_retiro o
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = o.cuenta_billetera_id
                         WHERE o.id = ? AND c.socio_comercial_id IS NOT NULL
                        """,
                        ordenId)
                .map(f -> f.get(0, UUID.class));
    }

    /** Quien respondio por el proveedor de prueba, sobre que orden, de quien era y que pidio contestar. Sin importes. */
    public void anotar(
            DSLContext dsl,
            String entidad,
            OrdenPorSimular orden,
            String respuesta,
            UUID operadorId,
            String rol,
            UUID traza,
            String ip,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento (entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, ip_origen,
                       correlation_id, valor_anterior, valor_nuevo, motivo, fecha_hora)
                VALUES (?, ?, 'CAMBIO_ESTADO', ?, ?, 'PANEL_ADMIN', ?::inet, ?, jsonb_build_object('estado', ?::text),
                        jsonb_build_object('respuesta', ?::text, 'interesados', to_jsonb(?::uuid[])),
                        'Respuesta pedida al proveedor de PRUEBA por un operador', ?::timestamptz)
                """,
                entidad,
                orden.ordenId(),
                operadorId,
                rol,
                ip,
                traza,
                orden.estado(),
                respuesta,
                orden.interesados().stream().sorted().toArray(UUID[]::new),
                ahora);
    }

    private static OrdenPorSimular orden(Record f) {
        return new OrdenPorSimular(
                f.get("id", UUID.class),
                f.get("estado", String.class),
                Dinero.de(
                        f.get("monto", BigDecimal.class),
                        Moneda.valueOf(f.get("moneda", String.class).strip())),
                f.get("solicitada_en", OffsetDateTime.class),
                Stream.of(f.get("titular", UUID.class), f.get("pedida_por", UUID.class))
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()));
    }
}
