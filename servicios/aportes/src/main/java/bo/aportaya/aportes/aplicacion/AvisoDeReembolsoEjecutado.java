package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.aportes.infraestructura.PagoRepositorio.Pago;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/**
 * El hecho {@code aportes.reembolso_ejecutado}: lo que {@code nucleo-financiero} necesita para devolver el dinero SIN adivinar.
 *
 * <p>El movimiento de dinero lo hace nucleo-financiero (invariante 12). {@code monto} nunca viaja sin su moneda (regla
 * 91.1.2) y el {@code canal} dice si el dinero paso por una billetera (y vuelve a ella) o salio por otra via. Los campos
 * {@code reembolsoId}, {@code grupoId}, {@code moneda} y {@code canal} son nuevos y compatibles hacia atras.
 */
final class AvisoDeReembolsoEjecutado {

    static final String TIPO = "aportes.reembolso_ejecutado";

    private AvisoDeReembolsoEjecutado() {}

    static EventoDominio de(
            DSLContext dsl, UUID reembolsoId, Pago pago, Obligacion obligacion, Dinero monto, UUID correlacion) {
        String canal = dsl.select(DSL.field("canal", String.class))
                .from(DSL.table(DSL.name("aportes", "pago")))
                .where(DSL.field("id", UUID.class).eq(pago.id()))
                .fetchOne(DSL.field("canal", String.class));
        return new EventoDominio(
                TIPO,
                "reembolso",
                reembolsoId,
                Map.of(
                        "reembolsoId", reembolsoId.toString(),
                        "pagoId", pago.id().toString(),
                        "obligacionId", obligacion.id().toString(),
                        "grupoId", obligacion.grupoId().toString(),
                        "monto", monto.toString(),
                        "moneda", monto.moneda().name(),
                        "canal", canal),
                correlacion);
    }
}
