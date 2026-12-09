package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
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
 * CU-24 · el asiento espejo de una recarga acreditada (H3.S1.M3).
 *
 * <p>Lo que la billetera le debe a la persona tiene que estar tambien en el mayor, o el mayor y el libro de billetera
 * dicen cosas distintas. La recarga es dinero que entro desde afuera:
 *
 * <ul>
 *   <li><b>Debe</b>: la cuenta del plan a la que apunta la billetera puente de custodia (lo que el banco custodia).
 *   <li><b>Haber</b>: {@code SALDO_USUARIOS} (pasivo exigible con las personas), en la moneda de la recarga.
 * </ul>
 *
 * <p>Sin mapeo en alguna de las dos patas no se asienta y, como el asiento es parte de la transaccion de la acreditacion,
 * tampoco se acredita ({@code AP-CU24-02}): no se inventa el plan de cuentas. La idempotencia no vive aca: el asiento
 * nace con la transaccion de {@code CU10RecargarSaldo.acreditar}, que es unica por {@code clave_idempotencia} y esta
 * bajo el bloqueo de la orden; si la transaccion no se escribe, el asiento se revierte con ella.
 */
@Component
public class AsientoEspejoDeRecarga {

    static final String SALDO_USUARIOS = ConsumoDeAportes.SALDO_USUARIOS;

    private final CU24RegistrarAsiento cu24;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentaContableRepositorio plan;
    private final CuentasLogicas logicas;

    public AsientoEspejoDeRecarga(
            CU24RegistrarAsiento cu24,
            CuentaBilleteraRepositorio cuentas,
            CuentaContableRepositorio plan,
            CuentasLogicas logicas) {
        this.cu24 = cu24;
        this.cuentas = cuentas;
        this.plan = plan;
        this.logicas = logicas;
    }

    /**
     * Escribe el asiento de la recarga y devuelve su identificador, para que la transaccion de billetera nazca enlazada.
     *
     * @param transaccionId la transaccion de billetera que va a existir: es el {@code origen_id} del asiento
     */
    public UUID asentar(
            DSLContext dsl, UUID cuentaPuente, UUID ordenId, UUID transaccionId, Dinero monto, ContextoSesion ctx) {
        String deCustodia = plan.codigoDe(
                        dsl,
                        cuentas.cuentaContableDe(dsl, cuentaPuente)
                                .orElseThrow(() -> sinMapeo(
                                        "La billetera puente de custodia no apunta a una cuenta del plan.", monto)))
                .orElseThrow(() -> sinMapeo("La cuenta del plan de la custodia no existe.", monto));
        String deUsuarios = logicas.codigoDe(SALDO_USUARIOS, monto.moneda())
                .orElseThrow(() -> sinMapeo(
                        "El saldo de las personas no tiene cuenta del plan en " + monto.moneda() + ".", monto));
        var asiento = cu24.ejecutar(
                dsl,
                new EntradaAsiento(
                        OrigenAsiento.BILLETERA,
                        transaccionId,
                        List.of(
                                new Partida(deCustodia, monto.monto(), BigDecimal.ZERO, monto.moneda()),
                                new Partida(deUsuarios, BigDecimal.ZERO, monto.monto(), monto.moneda())),
                        "Recarga de saldo, orden " + ordenId,
                        Optional.empty()),
                ctx);
        return asiento.asientoId();
    }

    private static ErrorDeNegocio sinMapeo(String mensaje, Dinero monto) {
        return new ErrorDeNegocio(
                CodigoError.de(24, 2),
                mensaje + " No se acredita sin su asiento (DECISION_REQUIRED de contabilidad).",
                Map.of("moneda", monto.moneda().name()));
    }
}
