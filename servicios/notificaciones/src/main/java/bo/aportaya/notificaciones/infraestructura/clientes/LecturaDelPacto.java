package bo.aportaya.notificaciones.infraestructura.clientes;

import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/**
 * Lo que los cuatro adaptadores comparten al leer la respuesta del dueño: lo obligatorio está, y un importe es una
 * cadena decimal NO negativa con a lo sumo dos decimales y una moneda que el sistema opera (regla 91.1.1 y 91.1.2).
 * Lo que no cumple es {@link RespuestaFueraDeContrato}: no se completa ni se redondea.
 */
final class LecturaDelPacto {

    private LecturaDelPacto() {}

    /** {@code {"monto": "500.00", "moneda": "BOB"}}, como viajan los importes en todos los contratos (cadena). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Importe(String monto, String moneda) {}

    record Leido(BigDecimal monto, String moneda) {}

    static <T> T requerido(T valor, String destino, String campo) {
        if (valor == null || (valor instanceof String texto && texto.isBlank())) {
            throw new RespuestaFueraDeContrato(destino, "falta " + campo);
        }
        return valor;
    }

    static Leido importe(Importe importe, String destino, String campo) {
        requerido(importe, destino, campo);
        try {
            BigDecimal monto = new BigDecimal(requerido(importe.monto(), destino, campo + ".monto"));
            if (monto.signum() < 0 || monto.scale() > 2) {
                throw new RespuestaFueraDeContrato(destino, campo + " no es un importe valido");
            }
            String moneda = Moneda.valueOf(requerido(importe.moneda(), destino, campo + ".moneda"))
                    .name();
            return new Leido(monto, moneda);
        } catch (NumberFormatException noEsNumero) {
            throw new RespuestaFueraDeContrato(destino, campo + " no es un importe valido");
        } catch (IllegalArgumentException monedaDesconocida) {
            if (monedaDesconocida instanceof RespuestaFueraDeContrato propia) {
                throw propia;
            }
            throw new RespuestaFueraDeContrato(destino, campo + " trae una moneda que el sistema no opera");
        }
    }
}
