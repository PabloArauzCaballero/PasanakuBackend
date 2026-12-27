package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.InvitacionEmitida;
import bo.aportaya.identidad.infraestructura.InvitacionesDeOperadorRepositorio;
import bo.aportaya.identidad.infraestructura.InvitacionesDeOperadorRepositorio.Operador;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-197 · Ver si la invitacion de un operador salio y mandar otra. No pide step-up: no cambia ningun acceso, porque el
 * destino es siempre el correo que ya se registro con step-up en el alta, y deja de poder usarse cuando la persona define
 * su clave.
 */
@Service
public class CU197InvitacionDeOperador {

    public enum Situacion {
        SIN_INVITACION,
        SIN_CONFIRMAR,
        ENVIADA,
        ACEPTADA,
        VENCIDA,
        ANULADA
    }

    public record Estado(
            Situacion situacion, Optional<InvitacionEmitida> ultima, boolean puedeReenviar, OffsetDateTime desde) {}

    private final Datos datos;
    private final InvitacionesDeOperadorRepositorio repositorio;
    private final EmisorDeInvitaciones emisor;
    private final Reloj reloj;

    public CU197InvitacionDeOperador(
            Datos datos, InvitacionesDeOperadorRepositorio repositorio, EmisorDeInvitaciones emisor, Reloj reloj) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.emisor = emisor;
        this.reloj = reloj;
    }

    /** Vacio si el id no es de personal interno. */
    @Transactional(readOnly = true)
    public Optional<Estado> consultar(UUID id, ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(
                ctx, dsl -> repositorio.operador(dsl, id).map(operador -> estado(dsl, operador, ahora)));
    }

    /** {@code false} si el id no es de personal interno. */
    @ConTurno
    @Transactional
    public boolean reenviar(UUID id, String motivo, ContextoSesion ctx, String ip, String agente) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> {
            var encontrado = repositorio.operador(dsl, id);
            if (encontrado.isEmpty()) {
                return false;
            }
            UUID usuario = encontrado.get().usuarioId();
            repositorio.serializar(dsl, usuario);
            Operador operador = repositorio.operador(dsl, usuario).orElseThrow();
            if (!"ACTIVO".equals(operador.estado())) {
                throw new ErrorDeNegocio(CodigoError.de(8, 10), "Esa cuenta no esta activa: no se le mandan enlaces.");
            }
            Estado actual = estado(dsl, operador, ahora);
            if (actual.situacion() == Situacion.ACEPTADA) {
                throw new ErrorDeNegocio(
                        CodigoError.de(8, 17),
                        "Esa persona ya definio su clave. Si no puede entrar, usa la recuperacion.");
            }
            if (!actual.puedeReenviar()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(8, 18), "Ya se mando una invitacion hace poco. Espera antes de mandar otra.");
            }
            emisor.emitirYEnviar(
                    dsl,
                    usuario,
                    AlcanceDeCuenta.ALTA,
                    BitacoraDeCuenta.Accion.INVITACION_REENVIADA,
                    new BitacoraDeCuenta.Actor(ctx.usuarioId(), ctx.rol(), BitacoraDeCuenta.ORIGEN_PANEL),
                    motivo,
                    UUID.fromString(ctx.traza().id()),
                    ip,
                    agente);
            return true;
        });
    }

    private Estado estado(DSLContext dsl, Operador operador, OffsetDateTime ahora) {
        var ultima = repositorio.ultima(dsl, operador.usuarioId());
        Situacion situacion = operador.conClave()
                ? Situacion.ACEPTADA
                : ultima.map(u -> situacionDe(u, ahora)).orElse(Situacion.SIN_INVITACION);
        if (situacion == Situacion.ACEPTADA || !"ACTIVO".equals(operador.estado())) {
            return new Estado(situacion, ultima, false, null);
        }
        var desde = repositorio.esperaHasta(dsl, operador.usuarioId(), ahora);
        return new Estado(situacion, ultima, desde.isEmpty(), desde.orElse(null));
    }

    static Situacion situacionDe(InvitacionEmitida ultima, OffsetDateTime ahora) {
        boolean vencida = !ultima.venceEn().isAfter(ahora);
        return switch (ultima.estado()) {
            case "CONSUMIDO" -> Situacion.ACEPTADA;
            case "ENVIADO" -> vencida ? Situacion.VENCIDA : Situacion.ENVIADA;
            case "EMITIDO" -> vencida ? Situacion.VENCIDA : Situacion.SIN_CONFIRMAR;
            default -> Situacion.ANULADA;
        };
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
