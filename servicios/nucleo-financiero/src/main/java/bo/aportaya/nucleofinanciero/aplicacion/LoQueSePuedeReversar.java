package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-14 · si una transaccion admite un reverso. Se mira al pedirlo y otra vez al autorizarlo ({@link CU14ReversarTransaccion}). */
final class LoQueSePuedeReversar {

    private final ReversoRepositorio reversos;
    private final DevolucionRepositorio devoluciones;

    LoQueSePuedeReversar(ReversoRepositorio reversos, DevolucionRepositorio devoluciones) {
        this.reversos = reversos;
        this.devoluciones = devoluciones;
    }

    ReversoRepositorio.Original exigir(DSLContext dsl, UUID transaccionId) {
        var original = reversos.original(dsl, transaccionId)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(14, 1), "Esa transaccion no existe."));
        // AP-CU14-01 · R-BIL-15.
        if (!original.esReversable()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 1), "Esa transaccion esta " + original.estado() + ": no se reversa.");
        }
        // Aportes sabe deshacer un reembolso (CU-19); garantia no sabe volver a sumar al fondo el de un recargo.
        if (original.esReembolsoDeUnAporte() && reversos.salioDelFondo(dsl, original.id())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 1),
                    "Un recargo devuelto no se reversa: la plata ya salio del fondo de garantia.");
        }
        if (reversos.yaFueReversada(dsl, original.id())) {
            throw new ErrorDeNegocio(CodigoError.de(14, 1), "Esa transaccion ya fue reversada.");
        }
        // Lo que entro a la persona por el reverso de una cuota por QR: deshacerlo dejaria plata sin dueño en la
        // custodia.
        if (devoluciones.tieneClaveQueEmpieza(dsl, original.id(), DevolucionDeCuotaPorQr.CLAVE)) {
            throw new ErrorDeNegocio(CodigoError.de(14, 1), "Esa plata viene de un reverso y no se deshace.");
        }
        ReversoDeUnReverso.exigirQueNoLoSea(dsl, reversos, original);
        return original;
    }

    /** AP-CU14-01 · R-BIL-51: lo que ya volvio por otra via no se devuelve otra vez. Saldria de la plata de otra persona. */
    void exigirSinDevolver(DSLContext dsl, ReversoRepositorio.Original original) {
        if (devoluciones.yaSeCerro(dsl, original.id())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 1), "Esa plata ya se repartio al terminar el grupo: no se puede reversar.");
        }
        if (original.montoTotal().monto().compareTo(devoluciones.devolvible(dsl, original.id())) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 1),
                    "Esa plata ya se devolvio, entera o en parte, por un reembolso o un reverso: no se puede reversar.");
        }
    }
}
