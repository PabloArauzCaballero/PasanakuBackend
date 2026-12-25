package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.infraestructura.InstruccionRepositorio.Instruccion;
import java.math.BigDecimal;

/**
 * Lo que el libro hizo por UN comprobante. Un rescate con ganancia tiene dos instrucciones (capital y rendimiento): se
 * informa como aplicado solo lo aplicado, y la linea sigue pendiente mientras falte una.
 */
record EnElLibro(String estado, BigDecimal aplicado) {

    static EnElLibro de(Instruccion i) {
        return new EnElLibro(i.estado(), "APLICADA".equals(i.estado()) ? i.monto() : BigDecimal.ZERO.setScale(2));
    }

    EnElLibro junto(EnElLibro otra) {
        return new EnElLibro("APLICADA".equals(estado) ? otra.estado : estado, aplicado.add(otra.aplicado));
    }
}
