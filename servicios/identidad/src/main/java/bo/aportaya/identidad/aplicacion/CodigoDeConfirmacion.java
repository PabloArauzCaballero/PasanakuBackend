package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.OperacionAConfirmar;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

/**
 * Condicion 158 · el codigo por correo con que una persona confirma un acto. Si no sale, no se abre nada: se le dice que no se
 * hizo, desde cuando pedir otro y que con un autenticador no hace falta esperar. El codigo nunca se saltea.
 */
final class CodigoDeConfirmacion {

    /** No salio el codigo por correo: falta un rato, o por ahora no quedan. */
    static final CodigoError SIN_CODIGO = CodigoError.de(4, 17);

    private static final DateTimeFormatter DIA_Y_HORA = DateTimeFormatter.ofPattern("d/M 'a las' HH:mm");

    private final Datos datos;
    private final AccesoRepositorio accesos;
    private final CorreoDeAccesoRepositorio correos;
    private final DesafioDeFactor desafio;

    CodigoDeConfirmacion(
            Datos datos, AccesoRepositorio accesos, CorreoDeAccesoRepositorio correos, DesafioDeFactor desafio) {
        this.correos = correos;
        this.datos = datos;
        this.accesos = accesos;
        this.desafio = desafio;
    }

    /** El correo dice para que es y el codigo sirve solo para esa {@code operacion}. {@code deDinero}: la operacion viene completa (cuenta, destino, monto, moneda y clave). */
    UUID mandar(OperacionAConfirmar operacion, boolean deDinero, ContextoSesion ctx) {
        String destino = datos.conContexto(ctx, dsl -> {
            // Dos pedidos a la vez de la misma persona no mandan dos correos.
            accesos.serializarPorUsuario(dsl, ctx.usuarioId());
            return correos.correoVerificadoDe(dsl, ctx.usuarioId())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(4, 6), "Tenes que enrolar tu segundo factor antes de continuar."));
        });
        var emision = desafio.emitirPorCorreo(ctx.usuarioId(), destino, operacion, deDinero);
        if (emision.id() != null) {
            return emision.id();
        }
        throw new ErrorDeNegocio(
                SIN_CODIGO,
                "Todavia no se hizo nada. Ahora no podemos mandarte el codigo: volve a pedirlo a partir del "
                        + diaYHora(emision.desde())
                        + ". Con un autenticador en tu telefono no hace falta esperar.",
                Map.of("desde", emision.desde().toString()));
    }

    /** El texto no lleva segundos: se dice el minuto en que ya se puede, no el anterior. */
    static String diaYHora(Instant desde) {
        return desde.plusSeconds(59)
                .truncatedTo(ChronoUnit.MINUTES)
                .atZone(Reloj.ZONA)
                .format(DIA_Y_HORA);
    }
}
