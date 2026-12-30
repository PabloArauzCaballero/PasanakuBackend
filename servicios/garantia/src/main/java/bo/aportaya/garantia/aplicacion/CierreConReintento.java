package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.CierreFrenadoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El cierre que no puede hacerse todavia (recargos por repartir, una devolucion sin resolver, el mayor que no cuadra) no
 * se pierde en la cola muerta: queda anotado, una tarea lo vuelve a intentar y una alarma lo muestra mientras dure.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class CierreConReintento {

    private static final Logger BITACORA = LoggerFactory.getLogger(CierreConReintento.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f5");

    private final CierreDelFondoDelModeloA cierre;
    private final CierreFrenadoRepositorio frenados;
    private final Datos datos;
    private final Outbox outbox;
    private final TransactionTemplate transaccion;

    public CierreConReintento(
            CierreDelFondoDelModeloA cierre,
            CierreFrenadoRepositorio frenados,
            Datos datos,
            Outbox outbox,
            PlatformTransactionManager transacciones) {
        this.cierre = cierre;
        this.frenados = frenados;
        this.datos = datos;
        this.outbox = outbox;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /** {@code false}: quedo frenado y anotado. */
    public boolean intentar(UUID grupoId, UUID correlationId) {
        try {
            cierre.cerrar(grupoId, correlationId);
            return true;
        } catch (ErrorDeNegocio frenado) {
            BITACORA.warn("cierre del fondo del grupo {} frenado ({})", grupoId, frenado.codigo());
            anotar(grupoId, correlationId);
            return false;
        }
    }

    /** Cuantos de los frenados cerraron en esta vuelta; uno que falla no detiene a los demas. */
    public int reintentarLosFrenados() {
        UUID correlacion = UUID.randomUUID();
        List<UUID> grupos = transaccion.execute(t -> datos.conContexto(contexto(correlacion), frenados::pendientes));
        int cerrados = 0;
        for (UUID grupo : grupos) {
            if (intentar(grupo, correlacion)) {
                cerrados++;
            }
        }
        return cerrados;
    }

    private void anotar(UUID grupoId, UUID correlationId) {
        transaccion.executeWithoutResult(t -> datos.conContexto(contexto(correlationId), dsl -> {
            if (!frenados.yaAnotado(dsl, grupoId)) {
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "garantia.cierre_frenado",
                                "grupo",
                                grupoId,
                                Map.of("grupoId", grupoId.toString()),
                                correlationId));
            }
            return null;
        }));
    }

    private static ContextoSesion contexto(UUID correlationId) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
    }
}
