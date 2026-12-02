package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que este servicio le contesta a {@code grupos} sobre las cuotas de un periodo (B-15, R8-18): cuantas obligaciones
 * {@code APORTE_PERIODICO} vigentes tiene. Lo usa la reconciliacion de cuotas de {@code grupos} para detectar un periodo
 * ABIERTO sin cuotas sin leer este esquema (invariante 11). Solo un conteo: ningun dato de personas ni importes.
 *
 * <p>Solo lee, y aun asi abre transaccion: el contexto viaja con {@code SET LOCAL} dentro de ella.
 */
@Service
public class ConsultarCuotasDelPeriodo {

    private final Datos datos;

    public ConsultarCuotasDelPeriodo(Datos datos) {
        this.datos = datos;
    }

    @Transactional(readOnly = true)
    public int generadas(UUID periodoId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM aportes.obligacion_aporte
                         WHERE periodo_id = ? AND tipo = 'APORTE_PERIODICO' AND estado <> 'ANULADO'
                        """,
                        periodoId)
                .get(0, Integer.class));
    }
}
