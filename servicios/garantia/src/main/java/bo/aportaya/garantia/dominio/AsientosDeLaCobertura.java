package bo.aportaya.garantia.dominio;

import static bo.aportaya.garantia.dominio.AporteAlFondo.CAJA_CUSTODIA;
import static bo.aportaya.garantia.dominio.AporteAlFondo.CUENTA_POR_COBRAR_AL_MOROSO;
import static bo.aportaya.garantia.dominio.AporteAlFondo.FONDO_DEL_GRUPO;
import static bo.aportaya.garantia.dominio.AporteAlFondo.POZO_DEL_GRUPO;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.List;
import java.util.Map;

/**
 * F3.S3.M2/M3 · los asientos que garantia PROPONE y {@code nucleo-financiero} registra (invariante 12), segun la tabla
 * de diseno de H3.S3. Cuentas logicas, todas del modelo A: ninguna de la empresa.
 *
 * <ul>
 *   <li>Cobertura de una cuota impaga: {@code D FONDO_DEL_GRUPO / H POZO_DEL_GRUPO}.
 *   <li>Nace la deuda del moroso: {@code D CUENTA_POR_COBRAR_AL_MOROSO / H FONDO_DEL_GRUPO}.
 *   <li>El moroso paga: {@code D CAJA_CUSTODIA / H CUENTA_POR_COBRAR_AL_MOROSO}.
 * </ul>
 */
public record AsientosDeLaCobertura(Dinero monto) {

    public AsientosDeLaCobertura {
        if (monto.esNegativo()) {
            throw new ErrorDeDominio("Un importe de cobertura nunca es negativo (regla 91.2.2).");
        }
    }

    public List<Map<String, Object>> cobertura() {
        return Partidas.dos(FONDO_DEL_GRUPO, POZO_DEL_GRUPO, monto);
    }

    public List<Map<String, Object>> nacimientoDeLaDeuda() {
        return Partidas.dos(CUENTA_POR_COBRAR_AL_MOROSO, FONDO_DEL_GRUPO, monto);
    }

    /**
     * El asiento que viaja en el evento de la cobertura: las dos partidas dobles en UN asiento, de origen COBERTURA,
     * identificado por la cobertura (un hecho, un asiento). Sin partidas si el monto es cero.
     */
    public Map<String, Object> comoCarga(java.util.UUID coberturaId) {
        var partidas = new java.util.ArrayList<>(cobertura());
        partidas.addAll(nacimientoDeLaDeuda());
        return Map.of("origenTipo", "COBERTURA", "origenId", coberturaId.toString(), "partidas", partidas);
    }

    /** El pago de la deuda con el fondo: origen COBRO_CXC, identificado por el pago que la salda. */
    public Map<String, Object> pagoComoCarga(java.util.UUID pagoId) {
        return Map.of("origenTipo", "COBRO_CXC", "origenId", pagoId.toString(), "partidas", pagoDeLaDeuda());
    }

    public List<Map<String, Object>> pagoDeLaDeuda() {
        return Partidas.dos(CAJA_CUSTODIA, CUENTA_POR_COBRAR_AL_MOROSO, monto);
    }

    /** Lo que sobro en el pozo vuelve al fondo y cancela la cuenta por cobrar: origen COBRO_CXC, por la cobertura. */
    public Map<String, Object> reintegroComoCarga(java.util.UUID coberturaId) {
        return Map.of(
                "origenTipo", "COBRO_CXC",
                "origenId", coberturaId.toString(),
                "partidas", Partidas.dos(POZO_DEL_GRUPO, CUENTA_POR_COBRAR_AL_MOROSO, monto));
    }
}
