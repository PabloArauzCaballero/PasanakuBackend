package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-80 · en la campana del backoffice, a quien pidio cambiar al administrador de un grupo: su pedido vencio (R-GRP-23). El
 * aviso es de esa persona, no de su cargo, y no nombra a nadie: lleva al grupo.
 */
@Service
public class AvisoDePedidoVencido {

    public static final String TIPO_DEL_EVENTO = "grupos.pedido_de_sustitucion_vencido";
    static final String CONSUMIDOR = "notificaciones.aviso_de_pedido_vencido";
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000006880");

    public record PedidoVencido(UUID eventoId, UUID pedidoId, UUID grupoId, UUID solicitadaPor, UUID correlacion) {}

    private final Datos datos;
    private final AvisoInternoRepositorio avisos;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("notificaciones");

    public AvisoDePedidoVencido(Datos datos, AvisoInternoRepositorio avisos, Reloj reloj) {
        this.datos = datos;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    /** @return {@code false} si ese evento ya se habia atendido */
    @Transactional
    public boolean registrar(PedidoVencido p) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(p.correlacion().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, p.eventoId(), CONSUMIDOR)) {
                return false;
            }
            avisos.crearUnaVez(
                    dsl,
                    "pedido-vencido:" + p.pedidoId(),
                    p.solicitadaPor(),
                    null,
                    "Venció un pedido tuyo",
                    "Pediste cambiar al administrador de un grupo y nadie lo decidió a tiempo. El grupo sigue como estaba. Si todavía hace falta, volvé a pedirlo.",
                    "INFO",
                    "/grupos/" + p.grupoId(),
                    reloj.ahora().atZone(Reloj.ZONA).toOffsetDateTime());
            return true;
        });
    }
}
