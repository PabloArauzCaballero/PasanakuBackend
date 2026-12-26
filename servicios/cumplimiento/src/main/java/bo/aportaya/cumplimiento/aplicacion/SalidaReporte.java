package bo.aportaya.cumplimiento.aplicacion;

import java.util.UUID;

/** CU-43 · lo que devuelven preparar un reporte y registrar su envio. */
public record SalidaReporte(
        UUID reporteId,
        int cantidadRegistros,
        boolean reporteEnCero,
        String urlArchivo,
        String hashArchivo,
        String numeroConstancia,
        boolean fueraDePlazo,
        Integer sinDeclaracion) {

    /** Fuera de la preparacion no se cuenta cuantos siguen sin declaracion. */
    public SalidaReporte(
            UUID reporteId,
            int cantidadRegistros,
            boolean reporteEnCero,
            String urlArchivo,
            String hashArchivo,
            String numeroConstancia,
            boolean fueraDePlazo) {
        this(
                reporteId,
                cantidadRegistros,
                reporteEnCero,
                urlArchivo,
                hashArchivo,
                numeroConstancia,
                fueraDePlazo,
                null);
    }
}
