package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.jooq.DSLContext;

/**
 * AP-CU14-01 · el reverso de una cuota, o de su reembolso, no se deshace. {@code aportes} ya dejo la cuota pendiente (o pagada) y no
 * sabe volver atras: la plata cambiaria de lado y la cuota no.
 */
final class ReversoDeUnaCuota {

    private ReversoDeUnaCuota() {}

    static void exigirQueNoLoSea(DSLContext dsl, ReversoRepositorio reversos, ReversoRepositorio.Original original) {
        if (!"REVERSO".equals(original.tipo())) {
            return;
        }
        reversos.aporteDeLaCadena(dsl, original.id()).ifPresent(tipo -> {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 1),
                    "DEVOLUCION".equals(tipo)
                            ? "Ese reverso anulo un reembolso y no se deshace: pedi el reembolso de nuevo."
                            : "Ese reverso devolvio una cuota y no se deshace: registra la cuota de nuevo.");
        });
    }
}
