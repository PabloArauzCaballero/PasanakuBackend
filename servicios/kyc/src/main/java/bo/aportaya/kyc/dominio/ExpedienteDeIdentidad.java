package bo.aportaya.kyc.dominio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Lo que ve quien revisa un expediente en el portal de riesgo.
 *
 * <p><b>El numero del documento no viaja</b>: solo el tipo y el lugar de expedicion.
 * Quien decide mira la foto y la compara con lo declarado; para eso no hace falta que
 * la cola sea un padron de numeros de cedula, y una lista que los lleva es una
 * filtracion esperando que alguien la exporte.
 *
 * <p>Vive en el dominio y no en infraestructura porque lo devuelve el caso de uso y lo
 * consume la pagina — y la pagina no depende de infraestructura (ArquitecturaTest).
 *
 * <p>H4.S3.M4: se mudo de identidad. El nombre, el telefono y el correo ya no salen de un JOIN con
 * {@code identidad.usuario}: el repositorio los deja vacios y el caso de uso los completa con
 * {@link #conTitular} desde la API de identidad (AMB-F10). kyc no los guarda.
 */
public record ExpedienteDeIdentidad(
        UUID verificacionId,
        UUID usuarioId,
        String nombreCompleto,
        String telefono,
        String documento,
        String estado,
        OffsetDateTime iniciadaEn,
        OffsetDateTime resueltaEn,
        String motivoRechazo,
        List<String> fotos,
        /** Hasta cuando vale el documento; {@code null} si el alta no la trajo. */
        LocalDate fechaExpiracionDocumento,
        String correo,
        /** La que declaro la persona, para compararla con el documento; la da identidad. */
        LocalDate fechaNacimiento,
        Integer edad) {

    /** Lo que guarda kyc: los datos de la persona los pone identidad despues. */
    public ExpedienteDeIdentidad(
            UUID verificacionId,
            UUID usuarioId,
            String nombreCompleto,
            String telefono,
            String documento,
            String estado,
            OffsetDateTime iniciadaEn,
            OffsetDateTime resueltaEn,
            String motivoRechazo,
            List<String> fotos,
            LocalDate fechaExpiracionDocumento,
            String correo) {
        this(
                verificacionId,
                usuarioId,
                nombreCompleto,
                telefono,
                documento,
                estado,
                iniciadaEn,
                resueltaEn,
                motivoRechazo,
                fotos,
                fechaExpiracionDocumento,
                correo,
                null,
                null);
    }

    /** Compatibilidad con expedientes anteriores al campo de contacto por correo. */
    public ExpedienteDeIdentidad(
            UUID verificacionId,
            UUID usuarioId,
            String nombreCompleto,
            String telefono,
            String documento,
            String estado,
            OffsetDateTime iniciadaEn,
            OffsetDateTime resueltaEn,
            String motivoRechazo,
            List<String> fotos,
            LocalDate fechaExpiracionDocumento) {
        this(
                verificacionId,
                usuarioId,
                nombreCompleto,
                telefono,
                documento,
                estado,
                iniciadaEn,
                resueltaEn,
                motivoRechazo,
                fotos,
                fechaExpiracionDocumento,
                null);
    }

    /** Sin fecha de vencimiento: los usos anteriores a que el alta la pidiera. */
    public ExpedienteDeIdentidad(
            UUID verificacionId,
            UUID usuarioId,
            String nombreCompleto,
            String documento,
            String estado,
            OffsetDateTime iniciadaEn,
            OffsetDateTime resueltaEn,
            String motivoRechazo,
            List<String> fotos) {
        this(
                verificacionId,
                usuarioId,
                nombreCompleto,
                null,
                documento,
                estado,
                iniciadaEn,
                resueltaEn,
                motivoRechazo,
                fotos,
                null,
                null);
    }

    /** Compatibilidad con usos anteriores que ya incluian fecha de vencimiento. */
    public ExpedienteDeIdentidad(
            UUID verificacionId,
            UUID usuarioId,
            String nombreCompleto,
            String documento,
            String estado,
            OffsetDateTime iniciadaEn,
            OffsetDateTime resueltaEn,
            String motivoRechazo,
            List<String> fotos,
            LocalDate fechaExpiracionDocumento) {
        this(
                verificacionId,
                usuarioId,
                nombreCompleto,
                null,
                documento,
                estado,
                iniciadaEn,
                resueltaEn,
                motivoRechazo,
                fotos,
                fechaExpiracionDocumento,
                null);
    }

    /** El mismo expediente con los datos de contacto del titular, tal como los devuelve identidad. */
    public ExpedienteDeIdentidad conTitular(String nombreCompleto, String telefono, String correo) {
        return new ExpedienteDeIdentidad(
                verificacionId,
                usuarioId,
                nombreCompleto,
                telefono,
                documento,
                estado,
                iniciadaEn,
                resueltaEn,
                motivoRechazo,
                fotos,
                fechaExpiracionDocumento,
                correo);
    }

    /** El mismo expediente con la fecha de nacimiento y la edad que calculo identidad. */
    public ExpedienteDeIdentidad conNacimiento(LocalDate fechaNacimiento, Integer edad) {
        return new ExpedienteDeIdentidad(
                verificacionId,
                usuarioId,
                nombreCompleto,
                telefono,
                documento,
                estado,
                iniciadaEn,
                resueltaEn,
                motivoRechazo,
                fotos,
                fechaExpiracionDocumento,
                correo,
                fechaNacimiento,
                edad);
    }

    /** Las cinco caras que exige la verificacion (contrato: {@code CaraDelExpediente}). */
    public static final List<String> CARAS =
            List.of("ANVERSO", "REVERSO", "SELFIE", "PERFIL_IZQUIERDO", "PERFIL_DERECHO");

    /** Sin las cinco fotos no se aprueba: aprobar a ciegas es no revisar. */
    public boolean completo() {
        return fotos.containsAll(CARAS);
    }

    /** Solo se decide lo que espera una decision; lo resuelto no se vuelve a decidir. */
    public boolean esperaDecision() {
        return "PENDIENTE".equals(estado) || "EN_REVISION".equals(estado);
    }

    /**
     * Vigente hoy: con fecha y sin pasar. Sin fecha es NO vigente a efectos de aprobar —
     * no hay forma de comprobarlo, y aprobar lo que no se puede comprobar es no revisar.
     */
    public boolean documentoVigente(LocalDate hoy) {
        return fechaExpiracionDocumento != null && !fechaExpiracionDocumento.isBefore(hoy);
    }
}
