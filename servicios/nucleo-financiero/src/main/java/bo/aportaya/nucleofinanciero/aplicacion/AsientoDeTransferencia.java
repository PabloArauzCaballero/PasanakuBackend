package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-12 y CU-24 · el asiento de una transferencia entre dos personas. La plata no sale de la custodia: cambia a quien se la debemos.
 *
 * <p>Debe y haber en {@code SALDO_USUARIOS}: el total del pasivo no cambia y queda el rastro de la operacion. De quien a quien lo
 * dicen las dos patas de la billetera, que son el auxiliar de esa cuenta. A un grupo no se transfiere ({@code AP-CU12-24}).
 *
 * <p>Sin cuenta del plan en esa moneda no se transfiere ({@code AP-CU24-02}): no se mueve plata sin su asiento.
 */
@Component
public class AsientoDeTransferencia {

    static final String SALDO_USUARIOS = ConsumoDeAportes.SALDO_USUARIOS;

    private final CU24RegistrarAsiento cu24;
    private final CuentasLogicas logicas;

    public AsientoDeTransferencia(CU24RegistrarAsiento cu24, CuentasLogicas logicas) {
        this.cu24 = cu24;
        this.logicas = logicas;
    }

    /**
     * @param transaccionId la transaccion de billetera que va a existir: es el {@code origen_id} del asiento
     * @param de la billetera de la que sale: es el auxiliar de la linea del debe
     * @param a la billetera a la que entra: el de la linea del haber
     */
    public UUID asentar(DSLContext dsl, UUID transaccionId, Dinero monto, UUID de, UUID a, ContextoSesion ctx) {
        String codigo = logicas.codigoDe(SALDO_USUARIOS, monto.moneda())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(24, 2),
                        "No hay cuenta del plan para los saldos en " + monto.moneda()
                                + ": no se transfiere sin su asiento.",
                        Map.of("moneda", monto.moneda().name())));
        var partidas = List.of(
                new Partida(codigo, monto.monto(), BigDecimal.ZERO, monto.moneda(), Optional.of(de)),
                new Partida(codigo, BigDecimal.ZERO, monto.monto(), monto.moneda(), Optional.of(a)));
        // Sin el concepto que escribio la persona: es texto libre y el mayor no carga datos personales (regla 90.2).
        return cu24.ejecutar(
                        dsl,
                        new EntradaAsiento(
                                OrigenAsiento.BILLETERA,
                                transaccionId,
                                partidas,
                                "Transferencia entre billeteras, transaccion " + transaccionId),
                        ctx)
                .asientoId();
    }
}
