package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.DifusionDeSoporte.Novedad;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import bo.aportaya.conversaciones.infraestructura.soporte.HistorialDelTicketRepositorio;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Lo unico que hace avanzar un ticket, siempre con su fila bloqueada: version +1, la fila, el historial y el outbox en
 * la misma transaccion (regla 98.3.3). El aviso a los sockets de ESTA replica sale despues del commit; a las demas les
 * llega por Kafka.
 */
@Component
public class AvanceDelTicket {

    private final HistorialDelTicketRepositorio historial;
    private final ObjectProvider<DifusionDeSoporte> difusion;

    public AvanceDelTicket(HistorialDelTicketRepositorio historial, ObjectProvider<DifusionDeSoporte> difusion) {
        this.historial = historial;
        this.difusion = difusion;
    }

    /** {@code actor} nulo: lo hizo el sistema. {@code visible}: la persona puede enterarse de que esto paso. */
    public void registrar(
            DSLContext dsl,
            TicketAtencionRecord t,
            String tipo,
            UUID actor,
            Map<String, String> datos,
            boolean visible,
            OffsetDateTime ahora,
            UUID correlacion) {
        t.setUltimaVersion(t.getUltimaVersion() + 1);
        if (visible) {
            t.setUltimoMovimientoEn(ahora);
        }
        PlazosDelTicket.proximo(t);
        t.store();
        historial.registrar(dsl, t.getId(), t.getUltimaVersion(), tipo, actor, datos, ahora);
        historial.publicar(
                dsl,
                t.getId(),
                t.getPersonaId(),
                t.getUltimaSecuencia(),
                t.getUltimaVersion(),
                tipo,
                visible,
                ahora,
                correlacion);
        avisarAlConfirmar(
                new Novedad(t.getId(), t.getPersonaId(), t.getUltimaSecuencia(), t.getUltimaVersion(), visible));
    }

    /** Soporte le escribio: que la persona se entere con la app cerrada (lo despacha notificaciones, CU-80). */
    public void respondido(DSLContext dsl, TicketAtencionRecord t, UUID correlacion) {
        historial.publicarRespuesta(
                dsl, t.getId(), t.getPersonaId(), t.getCodigo(), t.getUltimaSecuencia(), correlacion);
    }

    /** Un negocio reclamo una entrega: el cliente tiene que enterarse de que su plazo ya corre (CU-162). */
    public void reclamado(DSLContext dsl, TicketAtencionRecord t, UUID correlacion) {
        historial.publicarReclamo(dsl, t.getId(), t.getPersonaId(), t.getCodigo(), t.getUltimaSecuencia(), correlacion);
    }

    /** Una vez por vencimiento: si el plazo cambia y vuelve a vencer, se avisa de nuevo. No es un acto del historial. */
    public void vencido(DSLContext dsl, TicketAtencionRecord t, UUID correlacion) {
        t.setVencimientoAvisado(t.getProximoVencimientoEn());
        t.store();
        historial.publicarVencido(
                dsl, t.getId(), t.getCodigo(), t.getAsignadoA(), t.getProximoVencimientoEn(), correlacion);
    }

    private void avisarAlConfirmar(Novedad novedad) {
        DifusionDeSoporte destino = difusion.getIfAvailable();
        if (destino == null) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                destino.alActualizarse(novedad);
            }
        });
    }
}
