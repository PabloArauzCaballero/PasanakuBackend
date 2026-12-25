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
            OffsetDateTime creadoEn,
            int version,
            String rubro,
            String emailContacto,
            String telefonoContacto) {}

    /** Los datos del negocio que se corrigen mientras el expediente no este resuelto. */
    public record DatosDelNegocio(
            String razonSocial,
            String nit,
            String matriculaSeprec,
            String domicilioLegal,
            String rubro,
            String emailContacto,
            String telefonoContacto) {}

    /** Que hizo alguien sobre el expediente: los cuatro primeros son cargar, y quien carga no aprueba (R-PUB-30). */
    public enum Actuacion {
        DATOS,
        DOCUMENTO,
        REPRESENTANTE,
        BENEFICIARIOS,
        ENVIO_A_REVISION,
        CRIBADO,
        DECISION
    }

    public record Documento(
            UUID id,
            String tipo,
            String claveObjeto,
            String tipoContenido,
            int tamanoBytes,
            String huella,
            String estado,
            OffsetDateTime creadoEn) {

        private static final java.util.Set<String> DEL_NEGOCIO = java.util.Set.of("NIT", "MATRICULA_SEPREC");

        /**
         * Puede traer la cedula de una persona: lo abre solo cumplimiento, con motivo. Se nombra lo que NO es reservado: un
         * tipo nuevo nace cerrado.
         */
        public boolean reservado() {
            return !DEL_NEGOCIO.contains(tipo);
        }
    }

    public record Resumen(
            UUID socioId,
            String razonSocial,
            String estado,
            OffsetDateTime creadoEn,
            UUID expedienteId,
            boolean sinAdministrador) {}
}
