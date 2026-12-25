package bo.aportaya.publicidad.socios.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** La duda de si una persona del equipo es la duena declarada de un negocio (R-PUB-35, CU-143). */
public record PosibleVinculo(
        UUID id,
        UUID socioId,
        String razonSocial,
        UUID personaId,
        String dueno,
        String documento,
        NombreDePersona.Parecido parecido,
        Estado estado,
        UUID resueltoPor,
        boolean yaDecidio,
        OffsetDateTime desde) {

    public enum Estado {
        ABIERTO,
        MISMA_PERSONA,
        OTRA_PERSONA
    }

    public String documentoEnmascarado() {
        return "***" + (documento.length() > 3 ? documento.substring(documento.length() - 3) : "");
    }

    @Override
    public String toString() {
        return "PosibleVinculo[" + id + "]";
    }
}
