package bo.aportaya.auditoria.dominio;

import java.util.Arrays;
import java.util.Optional;

/**
 * CU-159 · Lo que el sistema detecta solo y una persona tiene que investigar. El texto lo lee quien abre Sistemas ›
 * Incidentes: dice que pasa y que mirar, nunca importes ni a quien (regla 90.2).
 */
public enum HechoGrave {
    CADENA_ROTA(
            "transparencia.cadena_rota",
            "SEV1",
            "La historia sellada de un grupo aparece alterada",
            "Lo que hoy dice la base no coincide con lo que se selló. No edites los bloques: primero hay que saber qué cambió."),
    SORTEO_QUE_NO_VERIFICA(
            "transparencia.sorteo_verificacion_fallida",
            "SEV1",
            "Un sorteo publicado no se puede verificar",
            "Al recalcular el orden con los datos publicados no da lo mismo. Puede estar mal el sorteo o lo que se publicó."),
    EXTRACTO_DESCUADRADO(
            "nucleo_financiero.extracto_descuadrado",
            "SEV2",
            "El extracto de una cuenta no cuadra con su saldo",
            "La suma de los movimientos no da el saldo guardado. La persona no puede descargar ese extracto."),
    DISCREPANCIA_CON_EL_PROVEEDOR(
            "nucleo_financiero.discrepancia_detectada",
            "SEV2",
            "El proveedor de pagos informó algo que no coincide",
            "Una carga o un retiro no se completó porque la respuesta del proveedor contradice a la orden."),
    LIQUIDACION_DESCUADRADA(
            "tarifas.liquidacion_descuadrada",
            "SEV2",
            "La liquidación del mes no cuadra con el libro contable",
            "Lo cobrado en comisiones no da el saldo de la cuenta de ingresos. El mes quedó sin cerrar.");

    private final String evento;
    private final String severidad;
    private final String titulo;
    private final String descripcion;

    HechoGrave(String evento, String severidad, String titulo, String descripcion) {
        this.evento = evento;
        this.severidad = severidad;
        this.titulo = titulo;
        this.descripcion = descripcion;
    }

    public static Optional<HechoGrave> de(String evento) {
        return Arrays.stream(values()).filter(h -> h.evento.equals(evento)).findFirst();
    }

    public String evento() {
        return evento;
    }

    public String severidad() {
        return severidad;
    }

    public String titulo() {
        return titulo;
    }

    public String descripcion() {
        return descripcion;
    }

    /** El servicio que lo detecto, con el nombre que usa la pantalla de servicios. */
    public String sistema() {
        return evento.substring(0, evento.indexOf('.')).replace('_', '-');
    }
}
