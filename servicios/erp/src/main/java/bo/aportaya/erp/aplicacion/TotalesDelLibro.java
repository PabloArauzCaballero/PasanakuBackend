package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * El debe y el haber de un periodo segun su dueno, el libro de {@code nucleo-financiero} (H4.S5.M1), o el rechazo que
 * corresponde. Es una llamada de red: quien la usa la hace FUERA de toda transaccion (invariante 6).
 *
 * <p>Aparte de {@link CU100AbrirCerrarPeriodo} para que el caso de uso no pase el limite de largo del barrido.
 */
final class TotalesDelLibro {

    private TotalesDelLibro() {}

    /**
     * @throws ErrorDeNegocio AP-CU100-06 si el libro no responde (no se cierra contra un cuadre que nadie verifico), o
     *     AP-CU100-07 si el periodo tiene asientos en mas de una moneda (no se sella una suma de monedas, regla 91.1.2)
     */
    static PeriodoRepositorio.Totales de(LibroContable libro, UUID periodoId) {
        var saldos = libro.saldosDelPeriodo(periodoId)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(100, 6),
                        "No se pudo leer el libro del periodo en el nucleo financiero: el periodo no se cierra hasta"
                                + " poder verificar el cuadre."));
        if (saldos.totales().size() > 1) {
            throw new ErrorDeNegocio(
                    CodigoError.de(100, 7),
                    "El periodo tiene asientos en mas de una moneda: el cierre no suma monedas distintas.");
        }
        return saldos.totales().stream()
                .findFirst()
                .map(t -> new PeriodoRepositorio.Totales(t.debe(), t.haber()))
                .orElseGet(() -> new PeriodoRepositorio.Totales(BigDecimal.ZERO, BigDecimal.ZERO));
    }
}
