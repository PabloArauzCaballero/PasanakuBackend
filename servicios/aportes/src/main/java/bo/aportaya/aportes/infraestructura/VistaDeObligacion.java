package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.dominio.ObligacionAPagar;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.impl.DSL;

/** B-39 · las columnas de la cuota tal como la ve quien paga, y como se leen. */
final class VistaDeObligacion {

    /**
     * La devolucion aprobada de esa cuota que el libro todavia no confirmo: la plata esta en camino, no devuelta.
     * SQL-SEGURO: literal de texto, sin entrada interpolada.
     */
    private static final Field<BigDecimal> DEVOLUCION_EN_CAMINO = DSL.field(
            """
            (SELECT sum(r.monto) FROM aportes.reembolso r
               JOIN aportes.pago p ON p.id = r.pago_id
              WHERE p.obligacion_id = obligacion_aporte.id
                AND COALESCE((SELECT h.estado_nuevo FROM aportes.historial_estado_reembolso h
                               WHERE h.reembolso_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1),
                             r.estado) = 'APROBADO')
            """,
            BigDecimal.class);

    static final List<Field<?>> CAMPOS = List.of(
            DSL.field("id", UUID.class),
            DSL.field("grupo_id", UUID.class),
            DSL.field("periodo_id", UUID.class),
            DSL.field("participante_id", UUID.class),
            DSL.field("tipo", String.class),
            DSL.field("saldo_pendiente", BigDecimal.class),
            DSL.field("moneda", String.class),
            DSL.field("estado", String.class),
            DSL.field("fecha_vencimiento", LocalDate.class),
            PagoEnProcesoRepositorio.TIENE_UN_PAGO_EN_PROCESO,
            DEVOLUCION_EN_CAMINO.as("devolucion_en_camino"));

    private VistaDeObligacion() {}

    static ObligacionAPagar de(Record f) {
        Moneda moneda = Moneda.valueOf(f.get("moneda", String.class));
        return new ObligacionAPagar(
                f.get("id", UUID.class),
                f.get("grupo_id", UUID.class),
                f.get("periodo_id", UUID.class),
                f.get("participante_id", UUID.class),
                f.get("tipo", String.class),
                Dinero.de(f.get("saldo_pendiente", BigDecimal.class), moneda),
                f.get("estado", String.class),
                f.get("fecha_vencimiento", LocalDate.class),
                f.get(PagoEnProcesoRepositorio.TIENE_UN_PAGO_EN_PROCESO),
                Optional.ofNullable(f.get("devolucion_en_camino", BigDecimal.class))
                        .map(monto -> Dinero.de(monto, moneda)));
    }
}
