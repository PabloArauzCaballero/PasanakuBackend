package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.RepartoDelCierreA5;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * ADR-056 A5 · lo que se compensa con la devolucion del moroso deja de deberse: le queda debiendo solo lo que su aporte no
 * alcanzo a saldar. Va en la transaccion del cierre, antes del castigo.
 */
final class CompensacionDelMoroso {

    private CompensacionDelMoroso() {}

    static void aplicar(DSLContext dsl, DeudaRepositorio deudas, UUID grupoId, RepartoDelCierreA5.Cierre cierre) {
        for (var linea : cierre.lineas()) {
            Dinero falta = linea.compensado();
            for (var deuda : deudas.bloquearLasDelParticipante(dsl, linea.participanteId())) {
                if (falta.esCero()
                        || !deuda.grupoId().equals(grupoId)
                        || deuda.saldo().moneda() != falta.moneda()) {
                    continue;
                }
                Dinero abono = falta.esMenorQue(deuda.capitalPendiente()) ? falta : deuda.capitalPendiente();
                if (abono.esCero()) {
                    continue;
                }
                if (!deudas.abonar(dsl, deuda.id(), abono, deuda.version())) {
                    throw new IllegalStateException("La deuda " + deuda.id() + " cambio de version bajo candado.");
                }
                falta = falta.menos(abono);
            }
        }
    }
}
