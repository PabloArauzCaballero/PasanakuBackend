package bo.aportaya.publicidad.socios.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Lo que se lee y escribe del expediente KYB (CU-143), sin dependencia de la base ni de la web. */
public final class ExpedienteKyb {

    private ExpedienteKyb() {}

    public record NuevoSocio(
            UUID socioId,
            UUID expedienteId,
            String razonSocial,
            String nit,
            String matriculaSeprec,
            String domicilioLegal,
            String rubro,
            String emailContacto,
            String telefonoContacto,
            UUID abiertoPor,
            String clave) {}

    public record Ficha(
            UUID socioId,
            String razonSocial,
            String nit,
            String matriculaSeprec,
            String domicilioLegal,
            String estadoSocio,
            UUID representanteLegalId,
            UUID expedienteId,
            String estado,
            UUID cribadoId,
            String resultadoCribado,
            boolean kycAprobado,
            String motivoDecision,
            UUID abiertoPor,
            OffsetDateTime resueltoEn,
            OffsetDateTime creadoEn) {}

    public record Documento(
            UUID id,
            String tipo,
            String claveObjeto,
            String tipoContenido,
            int tamanoBytes,
            String huella,
            String estado,
            OffsetDateTime creadoEn) {}

    public record Resumen(
            UUID socioId, String razonSocial, String estado, OffsetDateTime creadoEn, UUID expedienteId) {}
}
