package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Lee el aporte que salio de una billetera, para que su reembolso lo espeje. Solo lectura sobre el libro: no escribe nada.
 */
@Component
public class AporteAplicadoRepositorio {

    /**
     * El aporte que salio de una billetera: la transaccion, su asiento y las dos cuentas que movio. El tipo de la cuenta que
     * recibio dice de quien era la plata; el de la transaccion no: un recargo es RECARGO_MORA vaya al fondo o al grupo.
     */
    public record AporteAplicado(
            UUID transaccionId,
            UUID asientoId,
            UUID cuentaDelPagador,
            UUID cuentaDestino,
            String tipoDeCuentaDestino) {}

    /**
     * El aporte cobrado de ESE pago (clave {@code aporte-cobrado:<pagoId>}), sea quien sea el titular: el reembolso lo
     * pide por el pago y no conoce a quien pago. Vacio si el pago no salio de una billetera (u otro canal) o todavia no
     * se consumio el evento del cobro.
     */
    public Optional<AporteAplicado> delPago(DSLContext dsl, UUID pagoId) {
        return Datos.comoSistema(dsl, () -> {
            var tx = dsl.select(DSL.field("id", UUID.class), DSL.field("asiento_contable_id", UUID.class))
                    .from(DSL.table(DSL.name("nucleo_financiero", "transaccion_billetera")))
                    .where(DSL.field("origen_tipo", String.class).eq("OBLIGACION_APORTE"))
                    .and(DSL.field("clave_idempotencia", String.class).eq("aporte-cobrado:" + pagoId))
                    .fetchOne();
            if (tx == null || tx.get("asiento_contable_id", UUID.class) == null) {
                return Optional.<AporteAplicado>empty();
            }
            UUID id = tx.get("id", UUID.class);
            java.util.function.Function<String, UUID> cuenta =
                    sentido -> dsl.select(DSL.field("cuenta_billetera_id", UUID.class))
                            .from(DSL.table(DSL.name("nucleo_financiero", "movimiento_billetera")))
                            .where(DSL.field("transaccion_id", UUID.class).eq(id))
                            .and(DSL.field("sentido", String.class).eq(sentido))
                            .fetchOne(DSL.field("cuenta_billetera_id", UUID.class));
            UUID destino = cuenta.apply("CREDITO");
            String tipoDelDestino = dsl.select(DSL.field("tipo", String.class))
                    .from(DSL.table(DSL.name("nucleo_financiero", "cuenta_billetera")))
                    .where(DSL.field("id", UUID.class).eq(destino))
                    .fetchOne(DSL.field("tipo", String.class));
            return Optional.of(new AporteAplicado(
                    id, tx.get("asiento_contable_id", UUID.class), cuenta.apply("DEBITO"), destino, tipoDelDestino));
        });
    }

    /** La billetera, en la moneda del cobro, de la persona a cuyo nombre se cobro la cuota. */
    public Optional<UUID> billeteraDelTitular(DSLContext dsl, UUID transaccionId) {
        return Datos.comoSistema(dsl, () -> dsl
                .fetch(
                        """
                                SELECT b.id FROM nucleo_financiero.transaccion_billetera t
                                  JOIN nucleo_financiero.cuenta_billetera b
                                    ON b.usuario_id = t.iniciada_por AND b.moneda = t.moneda AND b.tipo = 'USUARIO'
                                 WHERE t.id = ? AND b.estado <> 'CERRADA'
                                """,
                        transaccionId)
                .stream()
                .findFirst()
                .map(f -> f.get(0, UUID.class)));
    }
}
