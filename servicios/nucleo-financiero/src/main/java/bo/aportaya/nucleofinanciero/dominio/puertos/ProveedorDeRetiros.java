package bo.aportaya.nucleofinanciero.dominio.puertos;

import bo.aportaya.plataforma.dominio.BancoPagador;

/** El {@link BancoPagador} de los retiros de personas y negocios. La clave es la de la orden y no cambia nunca. */
public interface ProveedorDeRetiros extends BancoPagador {

    /** Si hay alguien que pueda pagar. En falso no se acepta un retiro nuevo: retener sin quien pague no tiene salida. */
    boolean habilitado();
}
