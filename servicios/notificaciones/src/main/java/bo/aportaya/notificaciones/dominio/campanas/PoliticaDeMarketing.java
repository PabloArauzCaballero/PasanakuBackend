package bo.aportaya.notificaciones.dominio.campanas;

import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.time.LocalTime;
import java.time.OffsetDateTime;

/**
 * CU-181 · cuando y cuanto se le puede escribir a una persona por motivos comerciales. Puro.
 *
 * <p>El descanso es hora de pared de Bolivia y puede cruzar la medianoche (20:00 a 09:00). {@code provisoria} dice que
 * los valores todavia no los confirmo el negocio: la pantalla lo muestra.
 */
public record PoliticaDeMarketing(
        LocalTime descansoDesde, LocalTime descansoHasta, int maximoEnvios, int ventanaDias, boolean provisoria) {

    public PoliticaDeMarketing {
        if (descansoDesde.equals(descansoHasta)) {
            throw new IllegalArgumentException("El descanso tiene que empezar y terminar en horas distintas");
        }
        if (maximoEnvios < 1 || maximoEnvios > 30 || ventanaDias < 1 || ventanaDias > 90) {
            throw new IllegalArgumentException("El tope va de 1 a 30 avisos en 1 a 90 dias");
        }
    }

    /** Desde inclusive, hasta exclusive: a las 09:00 en punto ya se puede. */
    public boolean enDescanso(Instant momento) {
        LocalTime hora = momento.atZone(Reloj.ZONA).toLocalTime();
        return descansoDesde.isBefore(descansoHasta)
                ? !hora.isBefore(descansoDesde) && hora.isBefore(descansoHasta)
                : !hora.isBefore(descansoDesde) || hora.isBefore(descansoHasta);
    }

    /** La hora en que empieza el proximo descanso: un aviso comercial que no se entrego hasta ahi ya no se entrega. */
    public Instant proximoDescanso(Instant momento) {
        var local = momento.atZone(Reloj.ZONA);
        var hoy = local.with(descansoDesde);
        return (hoy.isAfter(local) ? hoy : hoy.plusDays(1)).toInstant();
    }

    /** Desde cuando cuentan los avisos ya enviados para el tope. */
    public OffsetDateTime inicioDeVentana(OffsetDateTime ahora) {
        return ahora.minusDays(ventanaDias);
    }
}
