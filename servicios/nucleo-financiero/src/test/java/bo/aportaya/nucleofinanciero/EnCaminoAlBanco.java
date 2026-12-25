package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.pruebas.ContratoDeQuienPagaPorBanco.Escrito;
import java.util.UUID;
import org.jooq.DSLContext;

/** Deja una orden EN_PROCESO, como despues de mandarla: para las pruebas de lo que pasa cuando el banco contesta. */
public final class EnCaminoAlBanco {

    private EnCaminoAlBanco() {}

    public static boolean dejar(DSLContext dsl, UUID ordenId) {
        if (!new OrdenRetiroRepositorio().enviarAlProveedor(dsl, ordenId)) {
            throw new IllegalStateException(
                    "la orden no quedo en camino: no existe, ya termino o esta conexion no la ve");
        }
        return true;
    }

    /** Lo que quedo escrito de esa orden: su estado y cuantas veces salio la plata en el libro. */
    public static Escrito escrito(DSLContext otraConexion, UUID ordenId) {
        var fila = otraConexion.fetchOne(
                """
                SELECT o.estado,
                       (SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera t
                         WHERE t.tipo = 'RETIRO' AND t.origen_id = o.id) AS salidas
                  FROM nucleo_financiero.orden_retiro o WHERE o.id = ?
                """,
                ordenId);
        String estado = fila.get("estado", String.class);
        return new Escrito(
                "EN_PROCESO".equals(estado),
                "PAGADA".equals(estado),
                "RECHAZADA".equals(estado),
                fila.get("salidas", Integer.class));
    }
}
