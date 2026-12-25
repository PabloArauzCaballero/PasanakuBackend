package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.Atencion;
import bo.aportaya.conversaciones.dominio.soporte.EstadoDeTicket;
import bo.aportaya.conversaciones.dominio.soporte.HorarioDeAtencion;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import java.time.Duration;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Component;

/**
 * Los vencimientos de un ticket (ADR-075 §6): se calculan en horas de atencion y se GUARDAN. Mientras se espera a la
 * persona el plazo de resolucion esta en pausa; al volver se corre lo que faltaba.
 */
@Component
public class PlazosDelTicket {

    private final ParametrosDeSoporte parametros;
    private final HorarioDeAtencion horario;

    public PlazosDelTicket(ParametrosDeSoporte parametros, HorarioDeAtencion horario) {
        this.parametros = parametros;
        this.horario = horario;
    }

    public void fijar(TicketAtencionRecord t, OffsetDateTime desde) {
        var plazos = parametros.sla().get(t.getPrioridad());
        t.setVencePrimeraRespuestaEn(horario.sumar(desde, plazos.primeraRespuesta()));
        t.setVenceResolucionEn(horario.sumar(desde, plazos.resolucion()));
        proximo(t);
    }

    /**
     * Cambiar la prioridad corre los vencimientos por la DIFERENCIA entre los dos plazos: lo ya consumido, lo pausado y
     * el plazo nuevo de una reapertura se conservan. La primera respuesta ya dada no se vuelve a juzgar.
     */
    public void cambiarPrioridad(TicketAtencionRecord t, String prioridad) {
        var antes = parametros.sla().get(t.getPrioridad());
        var ahora = parametros.sla().get(prioridad);
        t.setPrioridad(prioridad);
        if (t.getPrimeraRespuestaEn() == null) {
            t.setVencePrimeraRespuestaEn(
                    correr(t.getVencePrimeraRespuestaEn(), antes.primeraRespuesta(), ahora.primeraRespuesta()));
        }
        t.setVenceResolucionEn(correr(t.getVenceResolucionEn(), antes.resolucion(), ahora.resolucion()));
        proximo(t);
    }

    private OffsetDateTime correr(OffsetDateTime vence, Duration antes, Duration ahora) {
        Duration diferencia = ahora.minus(antes);
        return diferencia.isNegative() ? horario.restar(vence, diferencia.negated()) : horario.sumar(vence, diferencia);
    }

    public void pausar(TicketAtencionRecord t, OffsetDateTime ahora) {
        t.setPausadoDesde(ahora);
        proximo(t);
    }

    /** Lo que faltaba al pausar vuelve a contar desde ahora; si ya estaba vencido, sigue vencido. */
    public void reanudar(TicketAtencionRecord t, OffsetDateTime ahora) {
        if (t.getPausadoDesde() != null) {
            Duration faltaba = horario.entre(t.getPausadoDesde(), t.getVenceResolucionEn());
            if (!faltaba.isZero()) {
                t.setVenceResolucionEn(horario.sumar(ahora, faltaba));
            }
            t.setPausadoDesde(null);
        }
        proximo(t);
    }

    /** Reabrir empieza un plazo de resolucion nuevo; la primera respuesta ya se dio. */
    public void reabrir(TicketAtencionRecord t, OffsetDateTime ahora) {
        t.setResueltoEn(null);
        t.setVenceResolucionEn(
                horario.sumar(ahora, parametros.sla().get(t.getPrioridad()).resolucion()));
        proximo(t);
    }

    /** El vencimiento que ordena la bandeja: ninguno en pausa, resuelto o cerrado. */
    public static void proximo(TicketAtencionRecord t) {
        if (!EstadoDeTicket.valueOf(t.getEstado()).conPlazoVivo()) {
            t.setProximoVencimientoEn(null);
            return;
        }
        OffsetDateTime resolucion = t.getVenceResolucionEn();
        OffsetDateTime primera = t.getVencePrimeraRespuestaEn();
        t.setProximoVencimientoEn(
                t.getPrimeraRespuestaEn() == null && primera.isBefore(resolucion) ? primera : resolucion);
    }

    public Atencion atencion(OffsetDateTime ahora) {
        long peor = parametros.sla().values().stream()
                .mapToLong(p -> p.primeraRespuesta().toMinutes())
                .max()
                .orElseThrow();
        return new Atencion(
                horario.dias().stream().sorted().toList(),
                horario.desde(),
                horario.hasta(),
                horario.zona().getId(),
                horario.abiertoEn(ahora),
                Math.toIntExact(peor));
    }
}
