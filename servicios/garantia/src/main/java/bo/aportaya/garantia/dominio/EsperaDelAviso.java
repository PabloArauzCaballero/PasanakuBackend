package bo.aportaya.garantia.dominio;

import java.time.Duration;

/** Por que un aviso de mora todavia no se pudo resolver, y cada cuanto se vuelve a preguntar. */
public enum EsperaDelAviso {
    /** La cuota todavia se puede pagar: se retoma el dia siguiente al ultimo de gracia. */
    GRACIA,
    /** La persona ya pago y falta el debito. */
    PAGO_EN_CURSO,
    /** Aportes no contesto: nunca se lee como «debe» ni como «no debe». */
    SIN_RESPUESTA,
    /** Grupos no dijo de quien es el participante: no se adivina. */
    SIN_TITULAR,
    FALLO;

    private static final Duration PRIMERA = Duration.ofMinutes(5);
    private static final Duration TOPE = Duration.ofHours(1);

    /** Se duplica en cada intento, con tope: un servicio caido no se llena de preguntas. No vale para {@link #GRACIA}. */
    public Duration demora(int intentos) {
        Duration demora = PRIMERA.multipliedBy(1L << Math.clamp(intentos, 0, 10));
        return demora.compareTo(TOPE) > 0 ? TOPE : demora;
    }
}
