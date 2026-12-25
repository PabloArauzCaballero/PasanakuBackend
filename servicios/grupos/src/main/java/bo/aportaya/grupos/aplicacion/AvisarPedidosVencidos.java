package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.infraestructura.SolicitudDeSustitucionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-68 · R-GRP-23: a quien pidio cambiar a un administrador se le avisa si el pedido vencio sin que nadie lo decidiera. La
 * marca y el evento van en la misma transaccion, asi que sale una vez por pedido.
 */
@Service
public class AvisarPedidosVencidos {

    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000006823");

    private final Datos datos;
    private final SolicitudDeSustitucionRepositorio pedidos;
    private final Outbox outbox;
    private final Reloj reloj;

    public AvisarPedidosVencidos(Datos datos, SolicitudDeSustitucionRepositorio pedidos, Outbox outbox, Reloj reloj) {
        this.datos = datos;
        this.pedidos = pedidos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public List<UUID> avisar(int cuantos, Traza traza) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ContextoSesion.deSistema(PROCESO, traza), dsl -> {
            var vencidos = pedidos.tomarVencidosSinAvisar(dsl, ahora, cuantos);
            for (PedidoDeSustitucion p : vencidos) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "grupos.pedido_de_sustitucion_vencido",
                                "grupo",
                                p.grupoId(),
                                Map.of(
                                        "pedidoId", p.id().toString(),
                                        "grupoId", p.grupoId().toString(),
                                        "solicitadaPor", p.solicitadaPor().toString()),
                                p.correlacionId()));
            }
            return vencidos.stream().map(PedidoDeSustitucion::id).toList();
        });
    }
}
