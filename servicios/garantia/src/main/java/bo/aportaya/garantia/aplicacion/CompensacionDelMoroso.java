package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.RepartoDelCierreA5;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * ADR-056 A5 · lo que se compensa con la devolucion del moroso deja de deberse: le queda debiendo solo lo que su aporte no
 * alcanzo a saldar. Va en la transaccion del cierre, antes del castigo.
 */
final class CompensacionDelMoroso {

    static final String COMPENSADA = "garantia.deuda_compensada";

    private CompensacionDelMoroso() {}

    static void aplicar(
            DSLContext dsl,
            DeudaRepositorio deudas,
            Outbox outbox,
            UUID grupoId,
            UUID correlationId,
            RepartoDelCierreA5.Cierre cierre) {
        var porCuota = new DeudaDeLaCuotaRepositorio();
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
                var deudaId = deuda.id();
                porCuota.cuotaDe(dsl, deudaId)
                        .ifPresent(cuota -> outbox.emitir(
                                dsl,
                                new EventoDominio(
                                        COMPENSADA,
                                        "deuda_participante",
                                        deudaId,
                                        Map.of(
                                                "grupoId", grupoId.toString(),
                                                "obligacionId", cuota.toString(),
                                                "deudaId", deudaId.toString(),
                                                "monto", abono.toString(),
                                                "moneda", abono.moneda().name()),
                                        correlationId)));
            }
        }
    }
}
