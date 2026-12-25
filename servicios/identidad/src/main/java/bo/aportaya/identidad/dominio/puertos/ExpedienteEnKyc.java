package bo.aportaya.identidad.dominio.puertos;

import bo.aportaya.identidad.dominio.BorradorOnboardingDatos;
import bo.aportaya.identidad.dominio.DocumentoDeIdentidad;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * H4.S3.M4 · lo que identidad le pide a {@code kyc}, el dueno del expediente desde el corte (rutas internas
 * {@code /kyc/...} de {@code kyc.yaml}). Se pregunta por el contrato, nunca leyendo su base (98.1.1), y siempre FUERA de
 * una transaccion de identidad.
 *
 * <p>Toda falla de transporte (kyc caido, timeout, circuito abierto) sale como {@code ErrorDeNegocio} {@code
 * AP-CU01-13} (DEPENDIENTE_NO_DISPONIBLE): un error del contrato, nunca un 500. Un documento de otra persona sale como
 * {@code AP-CU01-03} con {@code detalle.campo = documento}, el mismo error que el alta devolvia antes del corte.
 */
public interface ExpedienteEnKyc {

    /** {@code true} si nadie mas registro ese documento (la cuenta incompleta que se retoma no cuenta). */
    boolean documentoDisponible(String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId);

    /**
     * F1.L4.M13: lo mismo que {@link #documentoDisponible} y, si el documento es de otra persona, quien es (solo para
     * avisarle por su canal verificado; nunca se le dice a quien intenta el alta). Por defecto no conoce al titular.
     */
    default DisponibilidadDelDocumento consultarDocumento(
            String hashNumero, String lugarExpedicion, UUID exceptoUsuarioId) {
        return new DisponibilidadDelDocumento(
                documentoDisponible(hashNumero, lugarExpedicion, exceptoUsuarioId), Optional.empty());
    }

    record DisponibilidadDelDocumento(boolean libre, Optional<UUID> titularId) {}

    /**
     * Reenvia el documento del alta (AMB-F11). Idempotente por persona: repetirlo con el mismo documento devuelve la
     * misma verificacion sin escribir nada nuevo.
     */
    UUID registrarDocumentoDelAlta(UUID usuarioId, DocumentoDeIdentidad documento, String numeroCifrado);

    /** El borrador vigente de ese correo y el documento de la cuenta incompleta, si kyc los tiene (AMB-F5). */
    BorradorDelAlta borradorDelAlta(String correo, UUID usuarioIncompleto);

    /** Borra el borrador de un alta ya completa. Si falla, vence solo a los siete dias: no es critico. */
    void eliminarBorrador(String correo);

    record DocumentoResumido(String tipo, String lugarExpedicion, LocalDate fechaExpiracion) {}

    record BorradorDelAlta(Optional<BorradorOnboardingDatos> borrador, Optional<DocumentoResumido> documento) {
        public static BorradorDelAlta vacio() {
            return new BorradorDelAlta(Optional.empty(), Optional.empty());
        }
    }
}
