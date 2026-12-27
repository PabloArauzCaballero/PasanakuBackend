package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Lo que nadie hace a mano (CU-161 §6): cerrar los tickets resueltos que la persona no volvio a tocar y dar de baja las
 * fotos subidas y nunca enviadas. Una transaccion por fila: que una falle no frena a las demas.
 */
@Service
public class MantenimientoDeSoporte {

    private static final Logger BITACORA = LoggerFactory.getLogger(MantenimientoDeSoporte.class);

    /** El proceso del sistema que mantiene los tickets (CU-161). */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000001611");

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final HiloDelTicketRepositorio hilo;
    private final AvanceDelTicket avance;
    private final ParametrosDeSoporte parametros;
    private final ObjectProvider<AlmacenDeArchivos> almacen;
    private final Duration pendienteVence;
    private final int lote;

    public MantenimientoDeSoporte(
            TransaccionDelChat tx,
            TicketRepositorio tickets,
            HiloDelTicketRepositorio hilo,
            AvanceDelTicket avance,
            ParametrosDeSoporte parametros,
            ObjectProvider<AlmacenDeArchivos> almacen,
            @Value("${aportaya.conversaciones.adjuntos.pendiente-vence}") Duration pendienteVence,
            @Value("${aportaya.conversaciones.retencion.lote}") int lote) {
        this.tx = tx;
        this.tickets = tickets;
        this.hilo = hilo;
        this.avance = avance;
        this.parametros = parametros;
        this.almacen = almacen;
        this.pendienteVence = pendienteVence;
        this.lote = lote;
    }

    public int cerrarResueltos() {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        var limite = tx.ahora().minus(parametros.cierreAutomatico());
        int cerrados = 0;
        for (UUID id : tx.ejecutar(ctx, dsl -> tickets.resueltosAntesDe(dsl, limite, lote))) {
            cerrados += tx.ejecutar(
                    ctx,
                    // La precondicion se vuelve a mirar con la fila bloqueada: si la persona escribio recien, no se
                    // cierra.
                    dsl -> tickets.resueltoAntesDe(dsl, id, limite)
                            .map(t -> {
                                t.setEstado("CERRADO");
                                t.setCerradoEn(tx.ahora());
                                avance.registrar(
                                        dsl,
                                        t,
                                        "ESTADO",
                                        null,
                                        Map.of("de", "RESUELTO", "a", "CERRADO"),
                                        true,
                                        tx.ahora(),
                                        TransaccionDelChat.correlacion(ctx));
                                return 1;
                            })
                            .orElse(0));
        }
        BITACORA.info("soporte: {} tickets resueltos se cerraron solos", cerrados);
        return cerrados;
    }

    /** Los que pasaron su plazo y nadie sabe: un aviso al equipo por vencimiento (CU-161). */
    public int avisarVencidos() {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        int avisados = tx.ejecutar(ctx, dsl -> {
            var filas = tickets.vencidosSinAvisar(dsl, tx.ahora(), lote);
            filas.forEach(t -> avance.vencido(dsl, t, TransaccionDelChat.correlacion(ctx)));
            return filas.size();
        });
        if (avisados > 0) {
            BITACORA.info("soporte: {} tickets vencidos avisados al equipo", avisados);
        }
        return avisados;
    }

    public int darDeBajaAbandonados() {
        var a = almacen.getIfAvailable();
        if (a == null) {
            return 0;
        }
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        int bajas = 0;
        for (var adjunto :
                tx.ejecutar(ctx, dsl -> hilo.abandonados(dsl, tx.ahora().minus(pendienteVence), lote))) {
            // Primero la fila (deja de poder enviarse) y despues el objeto.
            if (!tx.ejecutar(ctx, dsl -> hilo.darDeBaja(dsl, adjunto.getId()))) {
                continue;
            }
            bajas++;
            try {
                a.marcarDeBaja(ClaveObjeto.de(adjunto.getClaveObjeto()), "adjunto de soporte abandonado");
            } catch (RuntimeException caida) {
                BITACORA.warn("soporte: el almacen no dio de baja el adjunto {}", adjunto.getId());
            }
        }
        return bajas;
    }
}
