package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.TransferenciaRepositorio;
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
 * CU-12 y CU-24 · el asiento de una transferencia. La plata no sale de la custodia: cambia a quien se la debemos.
 *
 * <ul>
 *   <li>A otra persona: debe y haber en {@code SALDO_USUARIOS}. El total del pasivo no cambia; queda el rastro de la operacion,
 *       y de quien a quien lo dicen las dos patas de la billetera, que son el auxiliar de esa cuenta.
 *   <li>A un grupo: haber en {@code SALDO_GRUPOS}. Sin este asiento lo que se debe a las personas quedaba de mas en el mayor,
 *       y lo que se debe a los grupos, de menos.
 * </ul>
 *
 * <p>Sin cuenta del plan en esa moneda no se transfiere ({@code AP-CU24-02}): no se mueve plata sin su asiento.
 */
@Component
public class AsientoDeTransferencia {

    static final String SALDO_USUARIOS = ConsumoDeAportes.SALDO_USUARIOS;
    static final String SALDO_GRUPOS = "SALDO_GRUPOS";

    private final CU24RegistrarAsiento cu24;
    private final TransferenciaRepositorio transferencias;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentaContableRepositorio plan;
    private final CuentasLogicas logicas;

    public AsientoDeTransferencia(
            CU24RegistrarAsiento cu24,
            TransferenciaRepositorio transferencias,
            CuentaBilleteraRepositorio cuentas,
            CuentaContableRepositorio plan,
            CuentasLogicas logicas) {
        this.cu24 = cu24;
        this.transferencias = transferencias;
        this.cuentas = cuentas;
        this.plan = plan;
        this.logicas = logicas;
    }

    /** @param transaccionId la transaccion de billetera que va a existir: es el {@code origen_id} del asiento */
    UUID asentar(DSLContext dsl, UUID transaccionId, UUID origen, UUID destino, Dinero monto, ContextoSesion ctx) {
        var partidas = List.of(
                new Partida(codigo(dsl, origen, monto), monto.monto(), BigDecimal.ZERO, monto.moneda()),
                new Partida(codigo(dsl, destino, monto), BigDecimal.ZERO, monto.monto(), monto.moneda()));
        // Sin el concepto que escribio la persona: es texto libre y el mayor no carga datos personales (regla 90.2).
        return cu24.ejecutar(
                        dsl,
                        new EntradaAsiento(
                                OrigenAsiento.BILLETERA,
                                transaccionId,
                                partidas,
                                "Transferencia entre billeteras, transaccion " + transaccionId,
                                transferencias.grupoDeLaCuenta(dsl, destino)),
                        ctx)
                .asientoId();
    }

    private String codigo(DSLContext dsl, UUID cuentaId, Dinero monto) {
        Optional<String> codigo =
                switch (transferencias.tipoDeLaCuenta(dsl, cuentaId)) {
                    case "USUARIO" -> logicas.codigoDe(SALDO_USUARIOS, monto.moneda());
                    case "GRUPO" -> logicas.codigoDe(SALDO_GRUPOS, monto.moneda());
                    default -> cuentas.cuentaContableDe(dsl, cuentaId).flatMap(id -> plan.codigoDe(dsl, id));
                };
        return codigo.orElseThrow(() -> new ErrorDeNegocio(
                CodigoError.de(24, 2),
                "Una de las billeteras no tiene cuenta del plan en " + monto.moneda()
                        + ": no se transfiere sin su asiento.",
                Map.of("moneda", monto.moneda().name())));
    }
}
