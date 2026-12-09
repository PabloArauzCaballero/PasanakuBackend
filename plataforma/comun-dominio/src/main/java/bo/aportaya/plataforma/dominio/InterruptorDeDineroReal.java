package bo.aportaya.plataforma.dominio;

import java.util.Locale;
import java.util.Map;

/**
 * Interruptor de SERVIDOR del dinero real (D30, Pablo 2026-12-09): «produccion» es una beta cerrada con pagos
 * simulados, y esta es la llave que impide que un adaptador de pasarela real mueva plata mientras Pablo no cierre lo
 * juridico, el proveedor, el capital y lo fiscal.
 *
 * <p>Se lee de {@value #PROPIEDAD} con una conversion ESTRICTA: solo {@code true} o {@code false}. Un valor
 * ausente, vacio o con otra forma (el {@code 1}, {@code on} o {@code yes} que Spring aceptaria) hace fallar el
 * arranque nombrando la propiedad (regla 90.3.4: ningun secreto ni llave se arranca con un valor por defecto
 * silencioso). Apagado: solo opera el proveedor simulado y todo adaptador real se niega con
 * {@link #CODIGO_DINERO_REAL_DESHABILITADO}, un error del contrato y no un 500.
 */
public final class InterruptorDeDineroReal {

    public static final String PROPIEDAD = "aportaya.dinero-real.habilitado";

    /** {@code AP-CU99-07 DINERO_REAL_DESHABILITADO}: estable, documentado en {@code aportes.yaml}. */
    public static final CodigoError CODIGO_DINERO_REAL_DESHABILITADO = CodigoError.de(99, 7);

    private final boolean habilitado;

    private InterruptorDeDineroReal(boolean habilitado) {
        this.habilitado = habilitado;
    }

    /** Lectura estricta; {@code null}, vacio o cualquier cosa distinta de true/false aborta con la propiedad nombrada. */
    public static InterruptorDeDineroReal desde(String valor) {
        String limpio = valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
        return switch (limpio) {
            case "true" -> new InterruptorDeDineroReal(true);
            case "false" -> new InterruptorDeDineroReal(false);
            default ->
                throw new IllegalStateException(
                        PROPIEDAD + " debe declararse como true o false y no tiene valor por omision (valor recibido: «"
                                + (limpio.isEmpty() ? "vacio" : limpio.length() > 20 ? "ilegible" : limpio)
                                + "»). Produccion arranca con false hasta que Direccion habilite dinero real.");
        };
    }

    public static InterruptorDeDineroReal apagado() {
        return new InterruptorDeDineroReal(false);
    }

    public boolean habilitado() {
        return habilitado;
    }

    /** Primera linea de todo adaptador real: con la llave apagada la operacion no sale del servidor. */
    public void exigirHabilitado(String operacion) {
        if (!habilitado) {
            throw new ErrorDeNegocio(
                    CODIGO_DINERO_REAL_DESHABILITADO,
                    "El dinero real no esta habilitado en este entorno: la operacion no se ejecuta.",
                    Map.of("operacion", operacion));
        }
    }
}
