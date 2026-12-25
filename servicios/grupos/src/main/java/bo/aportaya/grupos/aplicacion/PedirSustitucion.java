package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.aplicacion.SustituirAdministrador.Entrada;
import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.dominio.SustitucionQueEspera;
import bo.aportaya.grupos.infraestructura.SolicitudDeSustitucionRepositorio;
import bo.aportaya.grupos.infraestructura.SustitucionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La primera de las dos personas (R-GRP-23): deja pedido el cambio de administrador y no cambia nada. La segunda lo aplica
 * con {@link SustituirAdministrador#aprobar}.
 */
@Service
public class PedirSustitucion {
    private final Datos datos;
    private final SustitucionRepositorio sustituciones;
    private final SolicitudDeSustitucionRepositorio pedidos;
    private final Reloj reloj;
    private final Duration vigencia;

    public PedirSustitucion(
            Datos datos,
            SustitucionRepositorio sustituciones,
            SolicitudDeSustitucionRepositorio pedidos,
            Reloj reloj,
            @Value("${aportaya.grupos.sustitucion.vigencia-del-pedido:P7D}") Duration vigencia) {
        if (vigencia.isNegative() || vigencia.isZero()) {
            throw new IllegalStateException(
                    "aportaya.grupos.sustitucion.vigencia-del-pedido tiene que ser mayor que cero");
        }
        this.vigencia = vigencia;
        this.datos = datos;
        this.sustituciones = sustituciones;
        this.pedidos = pedidos;
        this.reloj = reloj;
    }

    @Transactional
    public PedidoDeSustitucion dejar(Entrada entrada, ContextoSesion ctx) {
        SustituirAdministrador.exigirBackoffice(ctx);
        SustituirAdministrador.exigirCompleta(entrada);
        return datos.conContexto(ctx, dsl -> {
            sustituciones.bloquearGrupo(dsl, entrada.grupoId());
            var previo = pedidos.porClave(dsl, entrada.clave());
            if (previo.isPresent()) {
                var p = previo.get();
                boolean igual = p.grupoId().equals(entrada.grupoId())
                        && p.solicitadaPor().equals(ctx.usuarioId())
                        && p.motivo().equals(entrada.motivo())
                        && sustituciones
                                .participante(dsl, p.entranteParticipanteId())
                                .filter(e -> e.usuarioId().equals(entrada.nuevoAdministradorUsuarioId()))
                                .isPresent();
                if (!igual) {
                    throw SustituirAdministrador.error(9, "La clave de idempotencia pertenece a otra sustitucion.");
                }
                return p;
            }
            var saliente = SustituirAdministrador.vigente(sustituciones, dsl, entrada.grupoId());
            var entrante = sustituciones
                    .participanteActivo(dsl, entrada.grupoId(), entrada.nuevoAdministradorUsuarioId())
                    .orElseThrow(SustituirAdministrador::entranteNoActivo);
            SustituirAdministrador.exigirAdmisible(saliente, entrante, ctx);
            var ahora = reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
            var pedido = new PedidoDeSustitucion(
                    UUID.randomUUID(),
                    entrada.grupoId(),
                    saliente.id(),
                    entrante.id(),
                    entrada.clave(),
                    entrada.motivo(),
                    ctx.usuarioId(),
                    ahora,
                    UUID.fromString(ctx.traza().id()),
                    Optional.empty(),
                    ahora.plus(vigencia));
            pedidos.guardar(dsl, pedido);
            return pedido;
        });
    }

    /** La segunda persona dice que no: el grupo sigue como estaba. Repetirlo la misma persona devuelve lo mismo. */
    @Transactional
    public PedidoDeSustitucion rechazar(UUID grupoId, UUID pedidoId, String motivo, ContextoSesion ctx) {
        SustituirAdministrador.exigirBackoffice(ctx);
        return datos.conContexto(ctx, dsl -> {
            sustituciones.bloquearGrupo(dsl, grupoId);
            var pedido = pedidos.porId(dsl, grupoId, pedidoId).orElseThrow(SustituirAdministrador::noPendiente);
            if (pedido.rechazadaPor().filter(ctx.usuarioId()::equals).isPresent()) {
                return pedido;
            }
            SustituirAdministrador.deOtraPersona(pedidos, dsl, grupoId, pedidoId, ctx);
            if (sustituciones.porClave(dsl, pedidoId).isPresent()) {
                throw SustituirAdministrador.noPendiente();
            }
            if (pedido.vencioAl(reloj.ahora().atOffset(ZoneOffset.UTC))) {
                throw SustituirAdministrador.vencido();
            }
            boolean quedaria = sustituciones
                    .participante(dsl, pedido.entranteParticipanteId())
                    .filter(p -> p.usuarioId().equals(ctx.usuarioId()))
                    .isPresent();
            if (quedaria) {
                throw SustituirAdministrador.conflicto();
            }
            pedidos.rechazar(
                    dsl,
                    pedidoId,
                    ctx.usuarioId(),
                    TextoSinDatosPersonales.de(motivo),
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            return pedidos.porId(dsl, grupoId, pedidoId).orElseThrow();
        });
    }

    @Transactional(readOnly = true)
    public List<SustitucionQueEspera> pendientes(
            OffsetDateTime despuesDe, UUID despuesDeId, int cuantos, ContextoSesion ctx) {
        SustituirAdministrador.exigirBackoffice(ctx);
        return datos.conContexto(
                ctx,
                dsl -> pedidos.pendientes(
                        dsl, reloj.ahora().atOffset(ZoneOffset.UTC), despuesDe, despuesDeId, cuantos));
    }

    /** Quién quedaría administrando, para preguntar por su identidad antes de aprobar. A quien lo pidió no se le dice. */
    @Transactional(readOnly = true)
    public UUID entranteDelPedido(UUID grupoId, UUID pedidoId, ContextoSesion ctx) {
        SustituirAdministrador.exigirBackoffice(ctx);
        return datos.conContexto(ctx, dsl -> {
            var pedido = SustituirAdministrador.deOtraPersona(pedidos, dsl, grupoId, pedidoId, ctx);
            return sustituciones
                    .participante(dsl, pedido.entranteParticipanteId())
                    .orElseThrow(SustituirAdministrador::entranteNoActivo)
                    .usuarioId();
        });
    }
}
