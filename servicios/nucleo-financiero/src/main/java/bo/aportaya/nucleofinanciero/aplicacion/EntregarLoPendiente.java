package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.RestitucionesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-245 · lo que dos personas autorizaron con la entrega apagada, o con la billetera inactiva, se entrega cuando se puede.
 * Cada acto en su transaccion, con el candado del reverso: una correccion o una autorizacion no se le cruzan.
 */
@Service
public class EntregarLoPendiente {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000245");

    private final Datos datos;
    private final RestitucionesRepositorio restituciones;
    private final EntregaDeLoRecuperado entrega;
    private final Reloj reloj;

    public EntregarLoPendiente(
            Datos datos, RestitucionesRepositorio restituciones, EntregaDeLoRecuperado entrega, Reloj reloj) {
        this.datos = datos;
        this.restituciones = restituciones;
        this.entrega = entrega;
        this.reloj = reloj;
    }

    /** La lista de lo que falta entregar. */
    @Transactional(readOnly = true)
    public List<UUID> pendientes(UUID despuesDe, int limite, Traza traza) {
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        return datos.conContexto(ctx, dsl -> restituciones.porEntregar(dsl, despuesDe, limite));
    }

    @Transactional
    public EntregaDeLoRecuperado.Resultado entregar(UUID actoId, Traza traza) {
        var ctx = ContextoSesion.deSistema(PROCESO, traza);
        return datos.conContexto(ctx, dsl -> {
            var visto = restituciones.acto(dsl, actoId).orElseThrow();
            restituciones.bloquear(dsl, visto.reversoId());
            // Con el candado tomado se vuelve a mirar: otro pudo entregarlo o corregirlo.
            if (restituciones.yaCorregido(dsl, actoId)
                    || !restituciones.porEntregar(dsl, Integer.MAX_VALUE).contains(actoId)) {
                return EntregaDeLoRecuperado.Resultado.ENTREGADO;
            }
            var reverso = restituciones
                    .ver(dsl, visto.reversoId(), LocalDate.ofInstant(reloj.ahora(), Reloj.ZONA))
                    .orElseThrow();
            return entrega.entregar(
                    dsl,
                    visto,
                    reverso.transaccionOriginalId(),
                    ctx,
                    reloj.ahora().atOffset(ZoneOffset.UTC));
        });
    }
}
