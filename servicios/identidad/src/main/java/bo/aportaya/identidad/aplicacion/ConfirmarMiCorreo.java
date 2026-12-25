package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.GeneradorDeCodigoDeCorreo;
import bo.aportaya.identidad.infraestructura.TextoDeVerificacion;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-194 · El operador que ya entro confirma el correo de SU cuenta con un codigo. Una cuenta creada antes de las invitaciones
 * nunca lo hizo, y sin eso no le llega ningun aviso de seguridad y nadie lo nota ({@link CorreoDeContacto}).
 *
 * <p>El correo sale de la cuenta, nunca del pedido: el codigo no se puede mandar a otra casilla ni confirmar una ajena. Usa el
 * mismo codigo, limites e intentos que el alta ({@link VerificacionCorreoRepositorio}).
 */
@Service
public class ConfirmarMiCorreo {

    private final Datos datos;
    private final CorreoDeAccesoRepositorio correos;
    private final VerificacionCorreoRepositorio verificaciones;
    private final ConsumoDelCodigoDeCorreo consumo;
    private final CorreoDeVerificacion envio;
    private final GeneradorDeCodigoDeCorreo codigos;
    private final CupoDeCorreos cupo;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;

    public ConfirmarMiCorreo(
            Datos datos,
            CorreoDeAccesoRepositorio correos,
            VerificacionCorreoRepositorio verificaciones,
            ConsumoDelCodigoDeCorreo consumo,
            CorreoDeVerificacion envio,
            GeneradorDeCodigoDeCorreo codigos,
            CupoDeCorreos cupo,
            TransactionTemplate transaccion,
            Reloj reloj) {
        this.datos = datos;
        this.correos = correos;
        this.verificaciones = verificaciones;
        this.consumo = consumo;
        this.envio = envio;
        this.codigos = codigos;
        this.cupo = cupo;
        this.transaccion = transaccion;
        this.reloj = reloj;
    }

    /** @param destinoEnmascarado vacio si la cuenta no tiene correo cargado */
    public record Estado(boolean confirmado, Optional<String> destinoEnmascarado) {}

    public record CodigoPedido(UUID verificacionId, String destinoEnmascarado, OffsetDateTime expiraEn) {
        private static CodigoPedido de(VerificacionCorreoRepositorio.Solicitada s) {
            return new CodigoPedido(s.verificacionId(), s.destinoEnmascarado(), s.expiraEn());
        }
    }

    public Estado estado(ContextoSesion ctx) {
        return enTransaccion(
                ctx,
                dsl -> new Estado(
                        correos.correoVerificadoDe(dsl, ctx.usuarioId()).isPresent(),
                        correos.correoRegistradoDe(dsl, ctx.usuarioId()).map(TextoDeVerificacion::enmascarar)));
    }

    /** Manda el codigo fuera de toda transaccion. Si el correo falla lo dice, y el codigo queda invalidado. */
    public CodigoPedido enviarCodigo(UUID clave, String ip, String agente, ContextoSesion ctx) {
        String correo = suCorreo(ctx);
        OffsetDateTime ahora = ahora();
        var preparada = transaccion.execute(t -> verificaciones.preparar(
                correo, clave, ip, agente, ahora, ctx, dsl -> lugarDelPersonal(ctx.usuarioId())));
        if (!preparada.nueva()) {
            return CodigoPedido.de(preparada.salida());
        }
        UUID id = preparada.salida().verificacionId();
        try {
            if (codigos.seEnviaPorCorreo()) {
                envio.enviarCodigo(
                        correo,
                        preparada.codigo(),
                        Duration.between(ahora, preparada.salida().expiraEn()));
            }
        } catch (RuntimeException fallo) {
            cupo.devolver(preparada.reserva(), fallo);
            transaccion.executeWithoutResult(t -> verificaciones.invalidarPorFalloDeEnvio(id, ahora, ctx));
            throw new ErrorDeNegocio(CodigoError.de(1, 7), "No pudimos enviar el correo. Intenta nuevamente.");
        }
        transaccion.executeWithoutResult(t -> verificaciones.marcarEnviada(id, ahora, ctx));
        return CodigoPedido.de(preparada.salida());
    }

    /** Repetirlo con el correo ya confirmado no cambia nada. */
    public Estado confirmar(UUID verificacionId, String codigo, String ip, String agente, ContextoSesion ctx) {
        Estado antes = estado(ctx);
        if (antes.confirmado()) {
            return antes;
        }
        String correo = suCorreo(ctx);
        // Un codigo malo cuenta su intento aunque responda con error: por eso va en su propia transaccion.
        consumo.ejecutar(verificacionId, correo, codigo, ip, agente, ctx);
        enTransaccion(ctx, dsl -> {
            verificaciones.vincularAlAlta(dsl, verificacionId, correo, ctx.usuarioId(), ahora());
            return null;
        });
        return estado(ctx);
    }

    /** Sale de la parte del personal: que las altas hayan llenado la suya no le impide a un operador confirmar su correo. */
    private UUID lugarDelPersonal(UUID operador) {
        if (!codigos.seEnviaPorCorreo()) {
            return null;
        }
        var lugar = cupo.paraIngresar(operador);
        if (!lugar.hay()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 7),
                    "Por ahora no podemos mandar mas correos. Intenta mas tarde.",
                    Map.of("desde", lugar.desde().toString()));
        }
        return lugar.reserva();
    }

    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> acto) {
        return transaccion.execute(t -> datos.conContexto(ctx, acto));
    }

    private String suCorreo(ContextoSesion ctx) {
        return enTransaccion(ctx, dsl -> correos.correoRegistradoDe(dsl, ctx.usuarioId()))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(194, 1),
                        "Tu cuenta no tiene un correo cargado. Pediselo a quien administra los accesos."));
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
