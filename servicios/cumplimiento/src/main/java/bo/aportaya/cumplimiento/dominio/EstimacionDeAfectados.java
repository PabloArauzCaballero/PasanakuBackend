package bo.aportaya.cumplimiento.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-55 · un cambio en cuantas personas se cree que afecto un incidente. La anterior no se pisa (R-SEG-21). */
public record EstimacionDeAfectados(
        UUID id, int anterior, int cantidad, String motivo, String estado, UUID pedidaPor, OffsetDateTime pedidaEn) {

    public static final String PEDIDA = "PEDIDA";
}
