package bo.aportaya.nucleofinanciero.socios.dominio;

import java.util.UUID;

/**
 * Puerto: si una persona representa a un socio y con que rol. Lo responde {@code publicidad} por su operacion interna
 * {@code consultarRepresentacion} (1.4.0) con el token de servicio de nucleo (ADR-065, confianza cero, regla 98.6).
 *
 * <p>Tres respuestas y ninguna mas: representa (con rol), no representa (404 de publicidad) y <b>no se pudo saber</b>
 * (caido, lento, 5xx, cuerpo ilegible, otro socio en la respuesta, sin credencial). La tercera nunca se confunde con
 * la segunda: quien llama FALLA CERRADO con 503 y no muestra ningun numero (AP-CU148-02).
 */
public interface RepresentacionDeSocios {

    Veredicto consultar(UUID socioId, UUID usuarioId);

    sealed interface Veredicto permits Representa, NoRepresenta, NoVerificable {}

    record Representa(RolDelSocio rol, String estadoSocio) implements Veredicto {}

    record NoRepresenta() implements Veredicto {}

    /** {@code causa} es para la bitacora (sin datos de personas); al cliente no le llega. */
    record NoVerificable(String causa) implements Veredicto {}
}
