package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cuanto se le cobra al negocio por un pago con QR en su local. CERO por decision del usuario (2026-12-25), y esta escrito
 * en la configuracion ({@code aportaya.qr.comision-en-el-local}): no depende de que a {@code tarifas} le falte una fila. Sin
 * esto, ponerle precio a la compra en la tienda, que usa el mismo hecho generador, le cobraria tambien al pago en el local.
 */
@Component
class ComisionDelQrEnElLocal {

    /** Un valor que no sea uno de estos impide arrancar. */
    enum Politica {
        CERO,
        /** La que diga {@code tarifas} para una compra a un aliado; si no contesta, no se paga. */
        TARIFARIO
    }

    private final Politica politica;
    private final CotizadorDeComision tarifas;

    ComisionDelQrEnElLocal(
            @Value("${aportaya.qr.comision-en-el-local}") Politica politica, CotizadorDeComision tarifas) {
        this.politica = politica;
        this.tarifas = tarifas;
    }

    /** Vacio: no se pudo saber, y entonces no se paga. */
    Optional<Dinero> de(UUID pagoId, Dinero importe) {
        return politica == Politica.CERO
                ? Optional.of(Dinero.cero(importe.moneda()))
                : tarifas.costoDe(CU13PagarAlAliado.ORIGEN, pagoId, importe, ClaveDeComision.de(pagoId));
    }
}
