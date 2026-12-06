package bo.aportaya.publicidad.socios.dominio;

import bo.aportaya.publicidad.socios.dominio.ValidadorDeFila.ErrorDeCelda;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lo que se lee y escribe de una importacion de catalogo (CU-144), sin dependencia de la base ni de la web. */
public final class ImportacionDeCatalogo {

    private ImportacionDeCatalogo() {}

    public record Cabecera(
            UUID id,
            UUID socioId,
            String formato,
            String estado,
            int filasTotal,
            int filasValidas,
            int filasConError,
            String clave,
            UUID cargadaPor,
            OffsetDateTime creadaEn,
            OffsetDateTime confirmadaEn) {}

    /**
     * Una fila: {@code datos} son las columnas de la planilla tal cual; {@code claveImagen} es la clave del objeto de su
     * imagen en el almacen (interna, nunca sale por el contrato).
     */
    public record Fila(
            int numero,
            String estado,
            Map<String, String> datos,
            String claveImagen,
            List<ErrorDeCelda> errores,
            UUID publicacionId) {}

    public record Vista(Cabecera cabecera, List<Fila> filas, java.util.Optional<String> proximoCursor) {}

    /** El cursor de la vista previa es el numero de la ultima fila vista; vacio = desde el principio. */
    public static int numeroDelCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return 0;
        }
        int n = Integer.parseInt(cursor.trim());
        if (n < 0) {
            throw new IllegalArgumentException("cursor negativo");
        }
        return n;
    }

    /** «vigenteHasta» AAAA-MM-DD: vale todo ese dia, hasta el inicio del siguiente en America/La_Paz. */
    public static OffsetDateTime finDeVigencia(String fecha) {
        return java.time.LocalDate.parse(fecha)
                .plusDays(1)
                .atStartOfDay(java.time.ZoneId.of("America/La_Paz"))
                .toOffsetDateTime();
    }
}
