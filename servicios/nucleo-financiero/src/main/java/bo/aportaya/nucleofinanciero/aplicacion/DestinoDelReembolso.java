package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * A que billetera y a que cuenta del plan vuelve un reembolso. La cuota pagada con saldo vuelve a quien la debito. La pagada con
 * QR entro desde un banco y su otra pata es la custodia, que nunca la solto: vuelve al saldo de la persona. <i>Provisorio: el
 * destino lo confirma el usuario.</i>
 */
@Component
public class DestinoDelReembolso {

    record Destino(UUID billetera, String cuentaContable) {}

    private final AporteAplicadoRepositorio aportes;
    private final CuentasLogicas logicas;

    public DestinoDelReembolso(AporteAplicadoRepositorio aportes, CuentasLogicas logicas) {
        this.aportes = aportes;
        this.logicas = logicas;
    }

    Destino para(
            DSLContext dsl,
            ReembolsoEjecutado r,
            boolean porQr,
            AporteAplicadoRepositorio.AporteAplicado aporte,
            Supplier<String> cuentaDelPagador) {
        if (!porQr) {
            return new Destino(aporte.cuentaDelPagador(), cuentaDelPagador.get());
        }
        UUID billetera = aportes.billeteraDelTitular(dsl, aporte.transaccionId())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(12, 2),
                        "La persona no tiene billetera donde recibir el reembolso: se reintenta.",
                        Map.of("pagoId", r.pagoId().toString())));
        String personas = logicas.codigoDe(
                        ConsumoDeAportes.SALDO_USUARIOS, r.monto().moneda())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(24, 2),
                        "El saldo de las personas no tiene cuenta del plan en esa moneda.",
                        Map.of("moneda", r.monto().moneda().name())));
        return new Destino(billetera, personas);
    }
}
