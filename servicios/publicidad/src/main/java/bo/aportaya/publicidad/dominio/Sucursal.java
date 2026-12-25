package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.util.UUID;

/** Un local de un negocio (CU-168): donde atiende y donde se retira una compra. Coordenadas WGS 84 con seis decimales. */
public record Sucursal(
        UUID id,
        UUID socioId,
        String nombre,
        String direccion,
        String ciudad,
        String referencia,
        BigDecimal latitud,
        BigDecimal longitud,
        HorarioDeAtencion horario,
        boolean activa) {

    /** Lo que carga el negocio. */
    public record Datos(
            String nombre,
            String direccion,
            String ciudad,
            String referencia,
            BigDecimal latitud,
            BigDecimal longitud,
            HorarioDeAtencion horario) {}
}
