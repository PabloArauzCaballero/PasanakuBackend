package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.EscaleraDeRecordatorios;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.support.CronExpression;

/**
 * Que filas de la escalera sabe cumplir el trabajo de recordatorios. Una que no, se rechaza: ignorar parte de ella seria
 * avisar distinto de lo pedido.
 */
final class ReglasDeLaEscalera {

    private static final Logger BITACORA = LoggerFactory.getLogger(RecordatoriosDeAportes.class);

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

    /** Por que el trabajo no puede cumplir la fila; vacio si la cumple. */
    Optional<String> motivoDeRechazo(ProgramacionRepositorio.Escalon fila) {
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
        return Optional.ofNullable(motivo).map(m -> "programacion_recordatorio " + fila.id() + ": " + m);
    }

    /** Las filas activas que no se pueden cumplir se anotan en cada vuelta, sin esperar al dia que les toca. */
    int anotarRechazadas(List<ProgramacionRepositorio.Escalon> activas) {
        var motivos = activas.stream()
                .flatMap(fila -> motivoDeRechazo(fila).stream())
                .toList();
        motivos.forEach(motivo -> BITACORA.warn("recordatorios: {}", motivo));
        return motivos.size();
    }

    /**
     * La fila de hoy a la que ya le llego la hora. Una que no se puede cumplir deja sin aviso solo a su escalon: si hoy
     * no hay otra, se lanza.
     */
    Optional<ProgramacionRepositorio.Escalon> filaQueToca(List<ProgramacionRepositorio.Escalon> deHoy, LocalTime hora) {
        var cumplibles = deHoy.stream()
                .filter(fila -> motivoDeRechazo(fila).isEmpty())
                .toList();
        if (cumplibles.isEmpty() && !deHoy.isEmpty()) {
            exigirQueSeRespete(deHoy.getFirst());
        }
        return cumplibles.stream()
                .filter(fila -> !hora.isBefore(fila.horaEnvio()))
                .findFirst();
    }

    void exigirQueSeRespete(ProgramacionRepositorio.Escalon fila) {
        motivoDeRechazo(fila).ifPresent(motivo -> {
            throw new EscaleraRechazada(motivo);
        });
    }

    static final class EscaleraRechazada extends IllegalStateException {
        private EscaleraRechazada(String mensaje) {
            super(mensaje);
        }
    }
}
