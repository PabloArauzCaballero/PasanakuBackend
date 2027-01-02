package bo.aportaya.notificaciones.dominio.puertos;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Entregar un aviso push a un dispositivo (Ola 3, L2). Lo implementan FCM HTTP v1 y APNs (HTTP/2), detras de bandera
 * APAGADA hasta que Pablo entregue los proyectos (A4, DECISION_REQUIRED), y el simulador por omision.
 *
 * <p>Cada resultado pide una reaccion distinta: {@code ENTREGADO}; {@code TOKEN_INVALIDO} (el token ya no sirve: se marca
 * el canal y no se reintenta sin fin); {@code NO_DISPONIBLE} (seguro que no salio: no se pudo conectar o pidio esperar);
 * {@code CON_ERROR} (contesto un error suyo: casi seguro no salio) y {@code SIN_RESPUESTA} (se lo pasamos y no contesto:
 * pudo haber salido). CU-83 reintenta los tres ultimos con backoff y tope; una campana distingue, porque un aviso
 * comercial que pudo haber llegado cuenta para el tope de la persona.
 *
 * <p>El aviso no lleva contenido de nadie (C4): titulo y cuerpo fijos por hecho, y en {@code datos} solo
 * identificadores y la pantalla a abrir.
 */
public interface ProveedorDePush {

    /** {@code true} si no sale nada a la red: lo «entregado» por aca no es un aviso que la persona haya recibido. */
    default boolean simulado() {
        return false;
    }

    Entrega entregar(String tokenDispositivo, String claveIdempotencia, AvisoPush aviso);

    /**
     * {@code vence}: despues de esa hora el proveedor lo descarta en vez de entregarlo tarde. Vacio = lo que el proveedor
     * haga por omision (Firebase guarda hasta cuatro semanas): es lo que corresponde a los avisos de dinero y seguridad.
     */
    record AvisoPush(String titulo, String cuerpo, Map<String, String> datos, Optional<Instant> vence) {
        public AvisoPush {
            datos = datos == null ? Map.of() : Map.copyOf(datos);
        }

        public AvisoPush(String titulo, String cuerpo, Map<String, String> datos) {
            this(titulo, cuerpo, datos, Optional.empty());
        }
    }

    enum Estado {
        ENTREGADO,
        TOKEN_INVALIDO,
        NO_DISPONIBLE,
        CON_ERROR,
        SIN_RESPUESTA
    }

    record Entrega(Estado estado, String idExterno) {

        public static Entrega entregado(String idExterno) {
            return new Entrega(Estado.ENTREGADO, idExterno);
        }

        public static Entrega tokenInvalido() {
            return new Entrega(Estado.TOKEN_INVALIDO, null);
        }

        public static Entrega noDisponible() {
            return new Entrega(Estado.NO_DISPONIBLE, null);
        }

        public static Entrega conError() {
            return new Entrega(Estado.CON_ERROR, null);
        }

        public static Entrega sinRespuesta() {
            return new Entrega(Estado.SIN_RESPUESTA, null);
        }
    }
}
