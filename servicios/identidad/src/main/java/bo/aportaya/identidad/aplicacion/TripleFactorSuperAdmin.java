package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** Checks both possession factors after the password has been verified, before any session is opened. */
final class TripleFactorSuperAdmin {

    private final DesafioDeFactor desafio;
    private final CorreoDeAccesoRepositorio correos;

    TripleFactorSuperAdmin(DesafioDeFactor desafio, CorreoDeAccesoRepositorio correos) {
        this.desafio = desafio;
        this.correos = correos;
    }

    Optional<ResultadoDeAutenticacion> verificar(
            DSLContext dsl,
            UUID usuario,
            EntradaAutenticacion entrada,
            Optional<String> enrolado,
            boolean confiable,
            OffsetDateTime ahora) {
        if (enrolado.filter("TOTP"::equals).isEmpty()) {
            return Optional.of(ResultadoDeAutenticacion.rechazado(
                    CodigoError.de(4, 6), "Tu cuenta requiere un autenticador confirmado antes de ingresar."));
        }
        var correo = correos.correoVerificadoDe(dsl, usuario);
        if (correo.isEmpty()) {
            return Optional.of(ResultadoDeAutenticacion.rechazado(
                    CodigoError.de(4, 7), "Tu cuenta requiere un correo verificado para ingresar."));
        }
        if (entrada.codigoCorreo().isEmpty()) {
            var emision = desafio.emitirParaIngresar(usuario, "CORREO", correo.get(), entrada.ip());
            if (emision.id() == null) {
                return Optional.of(CierreDeIntento.codigoQueNoSalio(emision, ahora, CodigoError.de(4, 4)));
            }
            return Optional.of(new ResultadoDeAutenticacion(
                    false,
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    true,
                    confiable,
                    false,
                    Optional.of(CodigoError.de(4, 13)),
                    "Te enviamos un codigo al correo. Confirma ese codigo y el de tu autenticador para entrar."));
        }
        if (entrada.factorPresentado().isEmpty()) {
            return Optional.of(ResultadoDeAutenticacion.rechazado(
                    CodigoError.de(4, 13), "Completa el codigo del correo y el de tu autenticador."));
        }
        // Consume the email code first. A failed TOTP never leaves a reusable email challenge behind.
        boolean correoValido =
                desafio.validar(usuario, "CORREO", entrada.codigoCorreo().get());
        if (!correoValido
                || !desafio.validar(usuario, "TOTP", entrada.factorPresentado().get())) {
            return Optional.of(ResultadoDeAutenticacion.rechazado(
                    CodigoError.de(4, 4),
                    "Los codigos no son validos o vencieron. Solicita otro codigo por correo y volve a intentarlo."));
        }
        return Optional.empty();
    }
}
