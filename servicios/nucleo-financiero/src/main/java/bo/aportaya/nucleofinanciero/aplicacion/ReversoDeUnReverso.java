package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.jooq.DSLContext;

/**
 * AP-CU14-01 · R-BIL-53 · un reverso no se deshace. La billetera volveria atras, pero no el mayor (retiros y compras a un aliado) ni el
 * servicio dueño de la operacion (cuotas). Un tipo se permite recien con su prueba, aca y en la base; hoy, ninguno.
 */
final class ReversoDeUnReverso {

    private ReversoDeUnReverso() {}

    static void exigirQueNoLoSea(DSLContext dsl, ReversoRepositorio reversos, ReversoRepositorio.Original original) {
        if (!"REVERSO".equals(original.tipo())) {
            return;
        }
        throw new ErrorDeNegocio(
                CodigoError.de(14, 1), "Un reverso no se deshace: " + queHacer(reversos.origenDe(dsl, original.id())));
    }

    private static String queHacer(ReversoRepositorio.OrigenDelReverso origen) {
        // Un numero par de reversos deja la operacion en pie: registrarla otra vez la duplicaria.
        if (origen.sigueEnPie()) {
            return "la operacion original esta vigente. Si tiene un error, lo revisa Operaciones; no la registres otra vez.";
        }
        if (origen.esDeCuota()) {
            return "DEVOLUCION".equals(origen.tipo())
                    ? "pedi el reembolso de nuevo."
                    : "la persona tiene que pagar la cuota de nuevo.";
        }
        return "registra la operacion de nuevo.";
    }
}
