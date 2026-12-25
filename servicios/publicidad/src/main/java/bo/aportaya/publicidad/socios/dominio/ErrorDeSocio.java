package bo.aportaya.publicidad.socios.dominio;

import java.util.Map;
import java.util.Objects;

/**
 * Un desenlace del portal o del expediente del socio que el contrato {@code publicidad.yaml} 1.4.0 fija con su estado
 * HTTP propio: 404 (BOLA, sin contar si existe), 403 por rol, 409 por estado, 413 por tamano, 503 por dependencia caida.
 * El 422 sigue siendo {@code ErrorDeNegocio}. El {@code detalle} lleva lo que el cliente necesita para actuar (el campo,
 * los faltantes), nunca datos de una persona.
 */
public class ErrorDeSocio extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int estado;
    private final String codigo;
    private final transient Map<String, Object> detalle;

    public ErrorDeSocio(int estado, String codigo, String mensaje, Map<String, Object> detalle) {
        super(mensaje);
        this.estado = estado;
        this.codigo = Objects.requireNonNull(codigo, "codigo");
        this.detalle = Map.copyOf(Objects.requireNonNull(detalle, "detalle"));
    }

    public ErrorDeSocio(int estado, String codigo, String mensaje) {
        this(estado, codigo, mensaje, Map.of());
    }

    /** El socio (o lo pedido dentro de el) no existe para quien pregunta: 404 sin contar por que. */
    public static ErrorDeSocio noEncontrado() {
        return new ErrorDeSocio(404, "AP-VAL-05", "No encontramos lo que buscas.");
    }

    /** 403 a quien si esta vinculado, pero de antes de que hubiera roles: no puede nada hasta que le asignen uno. */
    public static ErrorDeSocio sinRolAsignado() {
        return new ErrorDeSocio(
                403,
                "AP-CU145-16",
                "Tu acceso a este negocio necesita que te asignen un rol. Pediselo a quien lo administra.");
    }

    public static ErrorDeSocio rolInsuficiente(String codigo) {
        return new ErrorDeSocio(403, codigo, "Tu rol en este socio no permite esta accion.");
    }

    /** 422 AP-CU144-04 SOCIO_NO_OPERABLE: el socio no esta en un estado que admita la accion (R0-641 #3). */
    public static ErrorDeSocio noOperable() {
        return new ErrorDeSocio(422, "AP-CU144-04", "El socio no puede hacer esto en su estado actual.");
    }

    public static ErrorDeSocio conflicto(String codigo, String mensaje) {
        return new ErrorDeSocio(409, codigo, mensaje);
    }

    /** 409: otra persona cambio lo mismo desde que se leyo (RFC 9110 13.1.1). Nada se piso. */
    public static ErrorDeSocio versionVieja(String codigo) {
        return new ErrorDeSocio(
                409, codigo, "Otra persona cambio esto mientras lo editabas. Volve a cargarlo para ver los cambios.");
    }

    public static ErrorDeSocio noDisponible(String codigo, String mensaje) {
        return new ErrorDeSocio(503, codigo, mensaje);
    }

    public int estado() {
        return estado;
    }

    public String codigo() {
        return codigo;
    }

    public Map<String, Object> detalle() {
        return detalle;
    }
}
