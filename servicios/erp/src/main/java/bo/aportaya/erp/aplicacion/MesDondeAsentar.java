package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio.Periodo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.Optional;
import org.jooq.DSLContext;

/**
 * El mes en el que entra una factura: el de su emision o, si ya cerro, el primero abierto que le sigue. La factura
 * conserva su fecha original y lo sellado no cambia (R-CTB-01).
 */
final class MesDondeAsentar {

    private MesDondeAsentar() {}

    /**
     * Vacio si ningun periodo contiene la fecha: ese ejercicio no se abrio y no hay nada cerrado que cuidar.
     *
     * @throws ErrorDeNegocio AP-CU103-12 si el mes cerro y no hay otro abierto despues
     */
    static Optional<Periodo> de(PeriodoRepositorio periodos, DSLContext dsl, LocalDate emision) {
        var propio = periodos.periodoDeLaFecha(dsl, emision);
        if (propio.isEmpty() || "ABIERTO".equals(propio.get().estado())) {
            return propio;
        }
        return Optional.of(
                periodos.primerAbiertoDesde(dsl, emision)
                        .orElseThrow(
                                () -> new ErrorDeNegocio(
                                        CodigoError.de(103, 12),
                                        "El mes de la factura ya cerro y no hay otro abierto donde asentarla: falta abrir un periodo.")));
    }
}
