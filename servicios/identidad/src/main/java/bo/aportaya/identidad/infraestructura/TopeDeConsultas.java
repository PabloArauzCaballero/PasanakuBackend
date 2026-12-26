package bo.aportaya.identidad.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Cuantas veces por hora puede una persona hacer una consulta sensible ({@code identidad.tope_de_consulta}).
 *
 * <p>Se cuenta en la base con una sola sentencia atomica: dos consultas simultaneas del mismo actor, o de dos replicas,
 * nunca superan el tope. La tabla es de control del sistema y se escribe con ese contexto solo lo que dura la sentencia.
 */
public final class TopeDeConsultas {

    private TopeDeConsultas() {}

    /** Cuenta esta consulta. {@code false} si el tope de la hora ya se alcanzo: no se consulta nada. */
    public static boolean contar(DSLContext dsl, UUID actor, String operacion, int topePorHora, OffsetDateTime ahora) {
        return Datos.comoSistema(
                        dsl,
                        () -> dsl.fetchOne(
                                """
                INSERT INTO identidad.tope_de_consulta (usuario_id, operacion, ventana_desde, cantidad)
                VALUES (?, ?, date_trunc('hour', ?::timestamptz), 1)
                ON CONFLICT (usuario_id, operacion, ventana_desde)
                DO UPDATE SET cantidad = identidad.tope_de_consulta.cantidad + 1
                WHERE identidad.tope_de_consulta.cantidad < ?
                RETURNING cantidad
                """,
                                actor,
                                operacion,
                                ahora,
                                topePorHora))
                != null;
    }
}
