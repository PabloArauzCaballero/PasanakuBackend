package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.EscaleraDeRecordatorios;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import java.time.LocalDate;
import java.time.LocalTime;
import org.springframework.scheduling.support.CronExpression;

/**
 * Que filas de la escalera sabe cumplir el trabajo de recordatorios. Una que no, se rechaza: ignorar parte de ella seria
 * avisar distinto de lo pedido.
 */
final class ReglasDeLaEscalera {

    /** La ultima hora del dia en que corre el trabajo: un escalon pedido mas tarde no saldria nunca. */
    private final LocalTime ultimaVuelta;

    ReglasDeLaEscalera(String cron) {
        var vueltas = CronExpression.parse(cron);
        LocalDate dia = LocalDate.of(2000, 1, 3);
        LocalTime ultima = LocalTime.MIN;
        for (var t = vueltas.next(dia.atStartOfDay().minusSeconds(1));
                t != null && t.toLocalDate().equals(dia);
                t = vueltas.next(t)) {
            ultima = t.toLocalTime();
        }
        this.ultimaVuelta = ultima;
    }

    static String tipoDe(EscaleraDeRecordatorios.Escalon escalon) {
        return switch (escalon) {
            case PREVIO, VENCIMIENTO -> RecordatoriosDeAportes.POR_VENCER;
            case GRACIA, POST_GRACIA -> RecordatoriosDeAportes.VENCIDO;
        };
    }

    void exigirQueSeRespete(ProgramacionRepositorio.Escalon fila) {
        String motivo = null;
        if (fila.repetirCada() != null || fila.maxRepeticiones() != 1) {
            motivo = "las repeticiones no estan implementadas (max_repeticiones 1 y sin repetir_cada)";
        } else if (!"SIEMPRE".equals(fila.condicion())) {
            motivo = "la unica condicion implementada es SIEMPRE";
        } else if (fila.horaEnvio().isAfter(ultimaVuelta)) {
            motivo = "hora_envio es posterior a la ultima vuelta del dia (" + ultimaVuelta + ")";
        } else if (!tipoDe(EscaleraDeRecordatorios.escalonDe(fila.desfaseDias()))
                .equals(fila.tipoDeEvento())) {
            motivo = "el evento de la fila no es el que corresponde a su desfase";
        }
        if (motivo != null) {
            throw new EscaleraRechazada("programacion_recordatorio " + fila.id() + ": " + motivo);
        }
    }

    static final class EscaleraRechazada extends IllegalStateException {
        private EscaleraRechazada(String mensaje) {
            super(mensaje);
        }
    }
}
