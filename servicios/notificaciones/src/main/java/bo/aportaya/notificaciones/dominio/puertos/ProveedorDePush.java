package bo.aportaya.notificaciones.dominio.puertos;

import java.util.Map;

/**
 * Entregar un aviso push a un dispositivo (Ola 3, L2). Lo implementan FCM HTTP v1 y APNs (HTTP/2), detras de bandera
 * APAGADA hasta que Pablo entregue los proyectos (A4, DECISION_REQUIRED), y el simulador por omision.
 *
 * <p>Tres resultados, porque piden tres reacciones distintas: {@code ENTREGADO}; {@code TOKEN_INVALIDO} (el token ya no
 * sirve: se marca el canal y no se reintenta sin fin); {@code NO_DISPONIBLE} (el proveedor no respondio o pidio
 * esperar: CU-83 reintenta con backoff y tope, y al agotarlo va a cola muerta).
 *
 * <p>El aviso no lleva contenido de nadie (C4): titulo y cuerpo fijos por hecho, y en {@code datos} solo
 * identificadores y la pantalla a abrir.
 */
public interface ProveedorDePush {

    Entrega entregar(String tokenDispositivo, String claveIdempotencia, AvisoPush aviso);

    record AvisoPush(String titulo, String cuerpo, Map<String, String> datos) {
        public AvisoPush {
            datos = datos == null ? Map.of() : Map.copyOf(datos);
        }
    }

    enum Estado {
        ENTREGADO,
        TOKEN_INVALIDO,
        NO_DISPONIBLE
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
    }
}
