package bo.aportaya.identidad.dominio;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * El caso de uso calcula o comprueba una clave, o abre otra transaccion dentro de la suya: pide su turno ({@link
 * TurnosDeCalculo}) ANTES de abrirla.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ConTurno {

    /** Cuantas conexiones necesita ademas de la suya: una por cada transaccion que abre dentro de otra. */
    int conexionesDeMas() default 1;
}
