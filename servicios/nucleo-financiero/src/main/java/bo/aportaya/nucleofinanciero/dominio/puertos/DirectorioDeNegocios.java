package bo.aportaya.nucleofinanciero.dominio.puertos;

import java.util.UUID;

/**
 * Puerto: si un negocio puede cobrar AHORA y como se llama. Lo sabe {@code publicidad}, que es duena del expediente. Se
 * pregunta al leer y al pagar su QR: el del mostrador esta impreso y sigue ahi despues de una suspension.
 */
public interface DirectorioDeNegocios {

    Respuesta consultar(UUID socioId);

    sealed interface Respuesta permits Habilitado, NoHabilitado, NoVerificable {}

    /** ACTIVO, con su razon social verificada: lo que quien paga tiene que ver antes de confirmar. */
    record Habilitado(String nombre) implements Respuesta {}

    /** No existe o no esta ACTIVO: {@code publicidad} no distingue y aca tampoco. */
    record NoHabilitado() implements Respuesta {}

    /** No se pudo saber: no se paga. {@code causa} es para la bitacora. */
    record NoVerificable(String causa) implements Respuesta {}
}
