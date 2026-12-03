package bo.aportaya.notificaciones.infraestructura.clientes;

import java.time.Duration;

/**
 * Los parámetros con que notificaciones le pregunta a un servicio dueño (regla 98.2). SINTÉTICOS: ninguno sale de
 * medir tráfico real; los fija el dueño del servicio en {@code aportaya.notificaciones.consultas.*}.
 *
 * @param tiempoMaximo lectura por intento (98.2.1: explícito, no el de la librería)
 * @param intentos intentos totales de un GET (98.2.2: solo GET, que es idempotente)
 * @param esperaInicial espera antes del segundo intento; crece ×2 con jitter ±50 %
 * @param ventana llamadas que mira el circuit breaker (y mínimo para juzgar)
 * @param umbralDeFallos porcentaje de fallos que lo abre
 * @param esperaAbierto cuánto deja de llamar antes de probar de nuevo
 */
public record ResilienciaDeConsultas(
        Duration tiempoMaximo,
        int intentos,
        Duration esperaInicial,
        int ventana,
        int umbralDeFallos,
        Duration esperaAbierto) {

    public ResilienciaDeConsultas {
        if (tiempoMaximo.isZero() || tiempoMaximo.isNegative() || intentos < 1 || ventana < 1) {
            throw new IllegalStateException("aportaya.notificaciones.consultas: parametros de resiliencia invalidos");
        }
    }

    /** Los valores sintéticos de application.yml; los usan las pruebas. */
    public static ResilienciaDeConsultas porOmision() {
        return new ResilienciaDeConsultas(
                Duration.ofSeconds(2), 3, Duration.ofMillis(200), 10, 50, Duration.ofSeconds(30));
    }
}
