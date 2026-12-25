package bo.aportaya.plataforma.dominio;

import java.util.Map;

/**
 * La operacion no se puede hacer porque el recurso ya esta en un estado que no la admite (por ejemplo, subir una foto a un
 * expediente que ya tiene decision): sale como {@code 409 Conflict} con su {@code AP-CU<NN>-<nn>} y sin efecto alguno.
 *
 * <p>Es una {@link ErrorDeNegocio}: el codigo y el detalle son los de siempre. Solo cambia el estado HTTP, para que el
 * cliente distinga «tu pedido esta mal» (422) de «el recurso cambio de estado y esto ya no aplica» (409, F1.L4.M20).
 */
public class ConflictoDeEstado extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public ConflictoDeEstado(CodigoError codigo, String mensaje) {
        super(codigo, mensaje);
    }

    public ConflictoDeEstado(CodigoError codigo, String mensaje, Map<String, Object> detalle) {
        super(codigo, mensaje, detalle);
    }

    @Override
    public int estadoHttp() {
        return 409;
    }
}
