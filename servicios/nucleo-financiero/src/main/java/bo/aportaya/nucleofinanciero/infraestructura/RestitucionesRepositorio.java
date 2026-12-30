package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Cuota;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Estado;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Tipo;
import bo.aportaya.nucleofinanciero.dominio.Restitucion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** CU-245 · las restituciones y sus actos. Cuanto falta lo dice siempre la base ({@code fn_bil_restitucion_pendiente}). */
@Component
public class RestitucionesRepositorio {

    private static final String RESTITUCION =
            """
            SELECT * FROM (
              SELECT r.id, r.transaccion_original_id, r.tipo, r.motivo, r.monto_reversado, r.ejecutada_en,
                     t.tipo AS tipo_de_transaccion, t.moneda,
                     nucleo_financiero.fn_bil_restitucion_pendiente(r.id) AS falta,
                     nucleo_financiero.fn_bil_acuerdo_al_dia(r.id, ?::date) AS al_dia
                FROM nucleo_financiero.reverso_transaccion r
                JOIN nucleo_financiero.transaccion_billetera t ON t.id = r.transaccion_original_id
               WHERE r.estado = 'EJECUTADO' AND r.transaccion_reverso_id IS NULL) x
            """;

    /** De la mas vieja a la mas nueva: la que mas espera, primero. {@code cerradas} nulo trae todas. */
    public List<Restitucion> pagina(
            DSLContext dsl,
            Boolean cerradas,
            Optional<OffsetDateTime> despuesDe,
            Optional<UUID> despuesDeId,
            LocalDate hoy,
            int limite) {
        var desde = despuesDe.orElse(null);
        return dsl.fetch(
                        RESTITUCION
                                + """
                                 WHERE (?::boolean IS NULL OR (x.falta = 0) = ?::boolean)
                                   AND (?::timestamptz IS NULL OR (x.ejecutada_en, x.id) > (?::timestamptz, ?::uuid))
                                 ORDER BY x.ejecutada_en, x.id LIMIT ?""",
                        hoy,
                        cerradas,
                        cerradas,
                        desde,
                        desde,
                        despuesDeId.orElse(null),
                        limite)
                .map(RestitucionesRepositorio::restitucion);
    }

    public Optional<Restitucion> ver(DSLContext dsl, UUID reversoId, LocalDate hoy) {
        return dsl.fetchOptional(RESTITUCION + " WHERE x.id = ?", hoy, reversoId)
                .map(RestitucionesRepositorio::restitucion);
    }

    /** El mismo candado que toma la base: dos actos a la vez sobre la misma deuda van uno detras del otro. */
    public void bloquear(DSLContext dsl, UUID reversoId) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtextextended('restitucion|' || ?::text, 0::bigint))", reversoId);
    }

    /** Quien pidio o autorizo el reverso: participo en el caso y no lo cierra (R-BIL-62). */
    public boolean participoEnElReverso(DSLContext dsl, UUID reversoId, UUID persona) {
        return Boolean.TRUE.equals(dsl.fetchValue(
                """
                SELECT EXISTS (SELECT 1 FROM nucleo_financiero.reverso_transaccion r
                                WHERE r.id = ? AND r.autorizada_por = ?)
                    OR EXISTS (SELECT 1 FROM nucleo_financiero.solicitud_reverso s
                                WHERE s.reverso_transaccion_id = ? AND s.solicitada_por = ?)""",
                reversoId,
                persona,
                reversoId,
                persona));
    }

    /** Vacio si choca con una unicidad: la misma clave, u otro acto que espera para ese reverso. */
    public Optional<UUID> registrarPedido(DSLContext dsl, NuevoActo a, OffsetDateTime ahora) {
        var id = dsl.fetchOptional(
                        """
                        INSERT INTO nucleo_financiero.acto_de_restitucion
                            (reverso_transaccion_id, tipo, monto, moneda, motivo, comprobante, recibido_en, tolerancia_dias,
                             corrige_id, clave_idempotencia, estado, solicitado_por, solicitado_en)
                        VALUES (?, ?, ?, ?, ?, ?, ?::date, ?::smallint, ?::uuid, ?, 'SOLICITADO', ?, ?::timestamptz)
                        ON CONFLICT DO NOTHING RETURNING id""",
                        a.reversoId(),
                        a.tipo().name(),
                        a.monto().monto(),
                        a.monto().moneda().name(),
                        a.motivo(),
                        a.comprobante(),
                        a.recibidoEn(),
                        a.toleranciaDias(),
                        a.corrigeId(),
                        a.clave(),
                        a.solicitadoPor(),
                        ahora)
                .map(r -> r.get("id", UUID.class));
        id.ifPresent(acto -> {
            int numero = 0;
            for (Cuota c : a.cuotas()) {
                dsl.execute(
                        "INSERT INTO nucleo_financiero.cuota_de_restitucion (acto_id, numero, vence_en, monto) VALUES (?, ?, ?, ?)",
                        acto,
                        (short) ++numero,
                        c.venceEn(),
                        c.monto());
            }
        });
        return id;
    }

    /** {@code SOLICITADO -> estado}, solo si sigue pendiente. */
    public boolean resolver(
            DSLContext dsl,
            UUID actoId,
            Estado estado,
            UUID quien,
            String motivo,
            UUID asientoId,
            OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE nucleo_financiero.acto_de_restitucion
                           SET estado = ?, resuelto_por = ?, resuelto_en = ?::timestamptz, motivo_rechazo = ?::varchar,
                               asiento_id = ?::uuid
                         WHERE id = ? AND estado = 'SOLICITADO'""",
                        estado.name(),
                        quien,
                        ahora,
                        motivo,
                        asientoId,
                        actoId)
                == 1;
    }

    public Optional<ActoDeRestitucion> acto(DSLContext dsl, UUID actoId) {
        return actos(dsl, actoId, null, List.of()).stream().findFirst();
    }

    public Optional<ActoDeRestitucion> porClave(DSLContext dsl, String clave) {
        return actos(dsl, null, clave, List.of()).stream().findFirst();
    }

    /** Los actos de esos reversos, del mas viejo al mas nuevo. */
    public Map<UUID, List<ActoDeRestitucion>> de(DSLContext dsl, Collection<UUID> reversos) {
        return actos(dsl, null, null, reversos).stream().collect(Collectors.groupingBy(ActoDeRestitucion::reversoId));
    }

    public boolean yaCorregido(DSLContext dsl, UUID actoId) {
        return Boolean.TRUE.equals(dsl.fetchValue(
                "SELECT EXISTS (SELECT 1 FROM nucleo_financiero.acto_de_restitucion WHERE corrige_id = ? AND estado <> 'RECHAZADO')",
                actoId));
    }

    /** Si otro pago vigente ya usa esa constancia. */
    /** Cobros autorizados que todavia no llegaron a quien los esperaba: ni entregados ni corregidos. */
    public List<UUID> porEntregar(DSLContext dsl, int limite) {
        return porEntregar(dsl, null, limite);
    }

    /** Desde el que sigue a {@code despuesDe} en el orden de pedido; {@code null} empieza por el mas viejo. */
    public List<UUID> porEntregar(DSLContext dsl, UUID despuesDe, int limite) {
        return dsl.fetch(
                        """
                        SELECT a.id FROM nucleo_financiero.acto_de_restitucion a
                         WHERE a.tipo IN ('RECUPERADA', 'PAGO') AND a.estado = 'AUTORIZADO'
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.acto_de_restitucion x
                                            WHERE x.corrige_id = a.id AND x.estado = 'AUTORIZADO')
                           AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.transaccion_billetera t
                                            WHERE t.origen_tipo = 'AJUSTE'
                                              AND t.clave_idempotencia = 'restitucion-entrega:' || a.id)
                           AND (?::uuid IS NULL OR (a.solicitado_en, a.id) >
                                (SELECT y.solicitado_en, y.id FROM nucleo_financiero.acto_de_restitucion y WHERE y.id = ?::uuid))
                         ORDER BY a.solicitado_en, a.id LIMIT ?""",
                        despuesDe,
                        despuesDe,
                        limite)
                .map(f -> f.get(0, UUID.class));
    }

    public boolean constanciaUsada(DSLContext dsl, String comprobante) {
        return Boolean.TRUE.equals(dsl.fetchValue(
                """
                SELECT EXISTS (
                  SELECT 1 FROM nucleo_financiero.acto_de_restitucion a
                   WHERE a.tipo IN ('RECUPERADA', 'PAGO') AND a.estado <> 'RECHAZADO'
                     AND lower(btrim(a.comprobante)) = lower(btrim(?))
                     AND NOT EXISTS (SELECT 1 FROM nucleo_financiero.acto_de_restitucion x
                                      WHERE x.corrige_id = a.id AND x.estado = 'AUTORIZADO'))""",
                comprobante));
    }

    /** Por uno de los tres: el acto, su clave o sus reversos. */
    private static List<ActoDeRestitucion> actos(DSLContext dsl, UUID id, String clave, Collection<UUID> reversos) {
        var filas = dsl.fetch(
                """
                SELECT a.* FROM nucleo_financiero.acto_de_restitucion a
                 WHERE a.id = ?::uuid OR a.clave_idempotencia = ?::varchar OR a.reverso_transaccion_id = ANY (?::uuid[])
                 ORDER BY a.solicitado_en, a.id""",
                id,
                clave,
                reversos.toArray(UUID[]::new));
        var cuotas = dsl.fetch(
                        "SELECT acto_id, vence_en, monto FROM nucleo_financiero.cuota_de_restitucion WHERE acto_id = ANY (?::uuid[]) ORDER BY numero",
                        (Object) filas.getValues("id", UUID.class).toArray(UUID[]::new))
                .intoGroups(
                        r -> r.get("acto_id", UUID.class),
                        r -> new Cuota(r.get("vence_en", LocalDate.class), r.get("monto", BigDecimal.class)));
        return filas.map(r -> acto(r, cuotas.getOrDefault(r.get("id", UUID.class), List.of())));
    }

    private static ActoDeRestitucion acto(Record r, List<Cuota> cuotas) {
        return new ActoDeRestitucion(
                r.get("id", UUID.class),
                r.get("reverso_transaccion_id", UUID.class),
                Tipo.valueOf(r.get("tipo", String.class)),
                Dinero.de(r.get("monto", BigDecimal.class), moneda(r)),
                r.get("motivo", String.class),
                r.get("comprobante", String.class),
                Optional.ofNullable(r.get("recibido_en", LocalDate.class)),
                Optional.ofNullable(r.get("tolerancia_dias", Integer.class)),
                Optional.ofNullable(r.get("corrige_id", UUID.class)),
                Estado.valueOf(r.get("estado", String.class)),
                r.get("solicitado_por", UUID.class),
                r.get("solicitado_en", OffsetDateTime.class),
                Optional.ofNullable(r.get("resuelto_por", UUID.class)),
                Optional.ofNullable(r.get("resuelto_en", OffsetDateTime.class)),
                Optional.ofNullable(r.get("motivo_rechazo", String.class)),
                Optional.ofNullable(r.get("asiento_id", UUID.class)),
                cuotas);
    }

    private static Restitucion restitucion(Record r) {
        return new Restitucion(
                r.get("id", UUID.class),
                r.get("transaccion_original_id", UUID.class),
                r.get("tipo_de_transaccion", String.class),
                r.get("tipo", String.class),
                r.get("motivo", String.class),
                Dinero.de(r.get("monto_reversado", BigDecimal.class), moneda(r)),
                Dinero.de(r.get("falta", BigDecimal.class), moneda(r)),
                r.get("ejecutada_en", OffsetDateTime.class),
                r.get("al_dia", Boolean.class));
    }

    private static Moneda moneda(Record r) {
        return Moneda.valueOf(r.get("moneda", String.class).trim());
    }

    public record NuevoActo(
            UUID reversoId,
            Tipo tipo,
            Dinero monto,
            String motivo,
            String comprobante,
            LocalDate recibidoEn,
            Integer toleranciaDias,
            UUID corrigeId,
            List<Cuota> cuotas,
            String clave,
            UUID solicitadoPor) {}
}
