package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.dominio.chat.AdjuntoDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.AdjuntoRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * La retencion del chat (R-CHT-01, D16), por lotes y reanudable: (1) vacia el contenido de los mensajes con
 * {@code retener_hasta} vencido y sin denuncia abierta, dejando la fila; (2) da de baja en MinIO, y despues en la
 * base, los adjuntos de mensajes purgados y los PENDIENTE abandonados (mas de 24 h). Cada lote es su transaccion: un
 * fallo a mitad no deshace lo ya purgado. Solo registra cantidades e identificadores (regla 90.2.1).
 */
@Service
public class RetencionDelChat {

    private static final Logger BITACORA = LoggerFactory.getLogger(RetencionDelChat.class);

    /** Lo que hizo una corrida. */
    public record Resultado(int purgados, int adjuntosDeBaja) {}

    private final TransaccionDelChat tx;
    private final MensajeRepositorio mensajes;
    private final AdjuntoRepositorio adjuntos;
    private final ObjectProvider<AlmacenDeArchivos> almacen;
    private final int lote;
    private final Duration pendienteVence;

    public RetencionDelChat(
            TransaccionDelChat tx,
            MensajeRepositorio mensajes,
            AdjuntoRepositorio adjuntos,
            ObjectProvider<AlmacenDeArchivos> almacen,
            @Value("${aportaya.conversaciones.retencion.lote}") int lote,
            @Value("${aportaya.conversaciones.adjuntos.pendiente-vence}") Duration pendienteVence) {
        if (lote < 1) {
            throw new IllegalStateException("aportaya.conversaciones.retencion.lote tiene que ser >= 1");
        }
        this.tx = tx;
        this.mensajes = mensajes;
        this.adjuntos = adjuntos;
        this.almacen = almacen;
        this.lote = lote;
        this.pendienteVence = pendienteVence;
    }

    public Resultado correr() {
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        int purgados = 0;
        int tanda;
        do {
            tanda = tx.ejecutar(ctx, dsl -> {
                var ahora = tx.ahora();
                int n = 0;
                for (UUID id : mensajes.vencidos(dsl, ahora, lote)) {
                    n += mensajes.purgar(dsl, id, ahora) ? 1 : 0;
                }
                return n;
            });
            purgados += tanda;
        } while (tanda == lote);
        int deBaja = darDeBajaAdjuntos(ctx);
        BITACORA.info("retencion del chat: {} mensajes purgados, {} adjuntos dados de baja", purgados, deBaja);
        return new Resultado(purgados, deBaja);
    }

    private int darDeBajaAdjuntos(ContextoSesion ctx) {
        var a = almacen.getIfAvailable();
        if (a == null) {
            BITACORA.warn(
                    "retencion del chat: sin almacen de archivos configurado; los adjuntos quedan para la proxima");
            return 0;
        }
        var candidatos =
                tx.ejecutar(ctx, dsl -> adjuntos.paraDarDeBaja(dsl, tx.ahora().minus(pendienteVence), lote));
        int n = 0;
        for (AdjuntoDelChat adjunto : candidatos) {
            try {
                a.marcarDeBaja(ClaveObjeto.de(adjunto.claveObjeto()), "retencion del chat");
            } catch (RuntimeException caida) {
                BITACORA.warn("retencion del chat: el almacen no dio de baja el adjunto {}", adjunto.id());
                continue;
            }
            n += tx.ejecutar(ctx, dsl -> adjuntos.darDeBaja(dsl, adjunto.id())) ? 1 : 0;
        }
        return n;
    }
}
