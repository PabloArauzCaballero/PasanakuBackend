package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.BorradorOnboardingDatos;
import bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * La parte de identidad del borrador de onboarding: la cuenta incompleta con ese correo y como se arma lo que devuelve
 * la confirmacion de correo.
 *
 * <p><b>H4.S3.M4 (AMB-F5, opcion a).</b> La tabla {@code borrador_onboarding} paso a {@code kyc}, que guarda el
 * borrador y lo expone. La confirmacion de correo (de identidad) lo sigue devolviendo mientras conviven las dos
 * versiones de la app: identidad se lo pide a kyc ({@link ExpedienteEnKyc#borradorDelAlta}) DESPUES de consumir el
 * codigo, fuera de su transaccion. El orden de antes se respeta: primero el borrador vigente; si no hay, la cuenta
 * incompleta con el documento que kyc tenga de ella; si no hay ninguna, un resultado limpio.
 */
@Component
public class BorradorOnboardingRepositorio {

    /** El unico estado del token que permite guardar el borrador: el codigo ya se confirmo. */
    static final String SOLO_CORREO_CONFIRMADO = "CONSUMIDO";

    public record UsuarioIncompleto(
            UUID id, String telefonoE164, String nombres, String apellidos, LocalDate fechaNacimiento) {}

    /** La cuenta abierta a medias con ese correo; se lee en la misma transaccion que consume el codigo. */
    public Optional<UsuarioIncompleto> usuarioIncompleto(DSLContext dsl, String correo) {
        Record fila = dsl.fetchOne(
                """
                SELECT u.id, u.telefono_e164, u.nombres, u.apellidos, u.fecha_nacimiento
                  FROM identidad.usuario u
                 WHERE u.correo = ? AND u.estado IN ('INCOMPLETO_KYC', 'PRE_REGISTRO')
                """,
                correo);
        if (fila == null) {
            return Optional.empty();
        }
        return Optional.of(new UsuarioIncompleto(
                fila.get("id", UUID.class),
                fila.get("telefono_e164", String.class),
                fila.get("nombres", String.class),
                fila.get("apellidos", String.class),
                fila.get("fecha_nacimiento", LocalDate.class)));
    }

    /**
     * Los datos parciales de la cuenta incompleta, con el documento que kyc tenga de ella (o sin el). El numero no
     * viaja: la persona lo vuelve a escribir. Con documento el paso pendiente es la actividad; sin el, el documento.
     */
    public static BorradorOnboardingDatos deUsuarioIncompleto(
            UsuarioIncompleto u, String correo, ExpedienteEnKyc.DocumentoResumido documento) {
        String tipoDoc = documento == null ? null : documento.tipo();
        return new BorradorOnboardingDatos(
                correo,
                u.telefonoE164(),
                u.nombres(),
                u.apellidos(),
                u.fechaNacimiento(),
                tipoDoc,
                null,
                documento == null ? null : documento.lugarExpedicion(),
                documento == null ? null : documento.fechaExpiracion(),
                null,
                null,
                null,
                null,
                null,
                tipoDoc != null ? "actividad" : "documento");
    }
}
