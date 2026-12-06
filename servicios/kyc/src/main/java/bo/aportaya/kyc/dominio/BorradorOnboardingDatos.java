package bo.aportaya.kyc.dominio;

import java.time.LocalDate;

/** Datos recolectados durante el onboarding para retomar el proceso si quedó incompleto (H4.S3.M4: copia, sin cambios). */
public record BorradorOnboardingDatos(
        String correo,
        String telefonoE164,
        String nombres,
        String apellidos,
        LocalDate fechaNacimiento,
        String tipoDocumento,
        String numeroDocumento,
        String lugarExpedicion,
        LocalDate fechaExpiracion,
        String actividadEconomica,
        String detalleActividad,
        String origenDeFondos,
        String detalleOrigen,
        String montoMensualEstimado,
        String pasoPendiente) {}
