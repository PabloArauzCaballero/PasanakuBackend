package bo.aportaya.entregas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;

/**
 * AP-CU28-09 · R-DES-01: la entrega ya tiene una orden de desembolso viva y este pedido trae OTRA clave. Es un
 * conflicto (409), no una regla de negocio incumplida por el pedido: reintentar con la clave original devuelve la
 * orden que ya existe. Antes salia como {@code 409 R-DES-01}, fuera del contrato y con el texto mal codificado (B2/B4).
 */
public class OrdenVivaExistente extends ErrorDeNegocio {

    private static final long serialVersionUID = 1L;

    public static final CodigoError CODIGO = CodigoError.de(28, 9);

    public OrdenVivaExistente(UUID ordenViva) {
        super(
                CODIGO,
                "Esa entrega ya tiene una orden de desembolso en curso: una sola orden viva por entrega, con clave de"
                        + " idempotencia única. Para reintentar, usá la misma clave de la primera orden.",
                ordenViva == null
                        ? java.util.Map.<String, Object>of()
                        : java.util.Map.<String, Object>of("ordenId", ordenViva.toString()));
    }
}
