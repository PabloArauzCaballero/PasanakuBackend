package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.SalidaRetencion;
import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-13 / CU-139 · apartar saldo desde la ruta HTTP. Con motivo de compra exige el segundo factor de quien compra: publicidad
 * lo transporta y este servicio, dueno del dinero, lo verifica contra la publicacion, el negocio, el importe y la clave.
 */
@Service
public class RetencionConfirmada {

    private static final String COMPRA = "COMPRA_A_ALIADO";
    private static final String MERCADO = "COMPRA_EN_MERCADO";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CU13RetenerSaldo retenciones;
    private final AutorizacionDePago autorizacion;

    public RetencionConfirmada(
            Datos datos,
            PlatformTransactionManager transacciones,
            CU13RetenerSaldo retenciones,
            AutorizacionDePago autorizacion) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.retenciones = retenciones;
        this.autorizacion = autorizacion;
    }

    public SalidaRetencion retener(
            EntradaRetencion entrada,
            String clave,
            Optional<Compra> compra,
            Optional<String> evidenciaDelMercado,
            ContextoSesion ctx) {
        soloConSuMotivo(entrada, COMPRA, compra);
        soloConSuMotivo(entrada, MERCADO, evidenciaDelMercado);
        boolean mercado = MERCADO.equals(entrada.motivo());
        if (!mercado && !COMPRA.equals(entrada.motivo())) {
            return retenciones.retener(entrada, clave, ctx);
        }
        var hecha = repetida(entrada, clave, ctx);
        if (hecha.isPresent()) {
            return hecha.get();
        }
        // Sin los datos de la compra no hay evidencia que comparar: es ausencia, y se decide como ausencia.
        var acto = mercado
                ? delMercado(entrada, clave)
                : compra.map(c -> acto(entrada, c)).orElseGet(() -> sinConfirmar(entrada, clave));
        var permiso = autorizacion.exigir(acto, mercado ? evidenciaDelMercado : compra.map(Compra::evidenciaMfa), ctx);
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            var previa = retenciones.repetida(dsl, entrada, clave, ctx);
            if (previa.isPresent()) {
                return previa.get();
            }
            autorizacion.gastar(dsl, permiso, acto, ctx);
            return retenciones.retener(entrada, clave, ctx);
        }));
    }

    private static void soloConSuMotivo(EntradaRetencion entrada, String motivo, Optional<?> confirmacion) {
        if (confirmacion.isPresent() && !motivo.equals(entrada.motivo())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(13, 5), "Esa confirmacion solo acompana a una retencion " + motivo + ".");
        }
    }

    private Optional<SalidaRetencion> repetida(EntradaRetencion entrada, String clave, ContextoSesion ctx) {
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> retenciones.repetida(dsl, entrada, clave, ctx)));
    }

    private static LigaduraDeRetiro acto(EntradaRetencion entrada, Compra compra) {
        return new LigaduraDeRetiro(
                Proposito.COMPRA,
                entrada.cuentaBilleteraId(),
                DestinoDeConfirmacion.deCompra(compra.publicacionId(), entrada.socioComercialId()),
                entrada.monto(),
                compra.claveDeCompra());
    }

    /** La persona confirma la OFERTA, que es la referencia de la retencion: sin oferta no hay que confirmar. */
    private static LigaduraDeRetiro delMercado(EntradaRetencion entrada, String clave) {
        return new LigaduraDeRetiro(
                Proposito.COMPRA_EN_MERCADO,
                entrada.cuentaBilleteraId(),
                entrada.referenciaId()
                        .orElseThrow(() -> new ErrorDeNegocio(
                                CodigoError.de(13, 5), "Una compra en el mercado tiene que decir que oferta compra.")),
                entrada.monto(),
                clave);
    }

    private static LigaduraDeRetiro sinConfirmar(EntradaRetencion entrada, String clave) {
        return new LigaduraDeRetiro(
                Proposito.COMPRA, entrada.cuentaBilleteraId(), entrada.cuentaBilleteraId(), entrada.monto(), clave);
    }

    /** @param claveDeCompra la {@code Idempotency-Key} que uso la persona, no la que publicidad deriva para esta retencion. */
    public record Compra(UUID publicacionId, String claveDeCompra, String evidenciaMfa) {

        /** Sin la evidencia: es un token firmado de la persona y no va a ningun log. */
        @Override
        public String toString() {
            return "Compra[publicacionId=" + publicacionId + "]";
        }
    }
}
