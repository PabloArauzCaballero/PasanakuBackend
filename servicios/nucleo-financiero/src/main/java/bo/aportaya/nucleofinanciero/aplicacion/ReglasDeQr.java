package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.EntradaPagoQr;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.EntradaQr;
import bo.aportaya.nucleofinanciero.infraestructura.QrRepositorio.Qr;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;

/** Lo que un QR interno exige al emitirse y al pagarse, igual si cobra una persona o un negocio. Sin tocar la base. */
final class ReglasDeQr {

    private static final int CONCEPTO_MAXIMO = 140;

    private ReglasDeQr() {}

    /** Rechaza lo que no se puede emitir; devuelve si es dinamico. */
    static boolean exigirEmitible(EntradaQr entrada, Moneda moneda) {
        boolean dinamico = "DINAMICO".equals(entrada.modalidad());
        if (!dinamico && !"ESTATICO".equals(entrada.modalidad())) {
            throw new ErrorDeNegocio(CodigoError.de(12, 7), "La modalidad del QR es DINAMICO o ESTATICO.");
        }
        boolean importeValido = dinamico
                ? entrada.monto()
                        .filter(m -> m.moneda() == moneda && m.esMayorQue(Dinero.cero(m.moneda())))
                        .isPresent()
                : entrada.monto().isEmpty();
        if (!importeValido) {
            throw new ErrorDeNegocio(
                    CodigoError.de(12, 7),
                    "El QR dinamico lleva un importe positivo en la moneda de la billetera; el estatico no lleva importe.");
        }
        if (entrada.concepto().filter(c -> c.length() > CONCEPTO_MAXIMO).isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(12, 7), "El concepto del QR admite hasta 140 caracteres.");
        }
        return dinamico;
    }

    static void exigirVigente(Qr qr, OffsetDateTime ahora) {
        if (!"VIGENTE".equals(qr.estado())) {
            throw new ErrorDeNegocio(CodigoError.de(12, 9), "Ese QR ya no esta disponible (" + qr.estado() + ").");
        }
        if (qr.expiraEn().filter(vence -> !ahora.isBefore(vence)).isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(12, 8), "Ese QR vencio. Pedi uno nuevo.");
        }
    }

    /** El QR dinamico se paga por SU importe, confirmado; el estatico, por el que la persona indica. */
    static Dinero importeConfirmado(Qr qr, EntradaPagoQr entrada) {
        if (qr.esDinamico()) {
            var fijado = qr.monto().orElseThrow();
            if (entrada.monto().filter(fijado::equals).isEmpty()) {
                throw new ErrorDeNegocio(CodigoError.de(12, 11), "Confirma el importe del QR: es " + fijado + ".");
            }
            return fijado;
        }
        var indicado = entrada.monto()
                .filter(m -> m.esMayorQue(Dinero.cero(m.moneda())) && m.moneda() == qr.moneda())
                .orElseThrow(() ->
                        new ErrorDeNegocio(CodigoError.de(12, 11), "Indica el importe a pagar, en la moneda del QR."));
        return indicado;
    }
}
