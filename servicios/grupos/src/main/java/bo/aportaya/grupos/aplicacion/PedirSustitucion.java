package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.aplicacion.SustituirAdministrador.Entrada;
import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.infraestructura.SolicitudDeSustitucionRepositorio;
import bo.aportaya.grupos.infraestructura.SustitucionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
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

    public PedirSustitucion(
            Datos datos, SustitucionRepositorio sustituciones, SolicitudDeSustitucionRepositorio pedidos, Reloj reloj) {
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
            var pedido = new PedidoDeSustitucion(
                    UUID.randomUUID(),
                    entrada.grupoId(),
                    saliente.id(),
                    entrante.id(),
                    entrada.clave(),
                    entrada.motivo(),
                    ctx.usuarioId(),
                    reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC),
                    UUID.fromString(ctx.traza().id()));
            pedidos.guardar(dsl, pedido);
            return pedido;
        });
    }

    @Transactional(readOnly = true)
    public List<PedidoDeSustitucion> pendientes(UUID grupoId, ContextoSesion ctx) {
        SustituirAdministrador.exigirBackoffice(ctx);
        return datos.conContexto(ctx, dsl -> pedidos.pendientes(dsl, grupoId));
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
