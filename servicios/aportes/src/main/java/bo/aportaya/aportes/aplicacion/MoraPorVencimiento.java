package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R19-01 · P-16 por el vencimiento real: una corrida pasa a {@code EN_MORA}, en UNA transaccion, toda cuota con la gracia
 * vencida e impaga, con su rastro y su {@code aportes.cuota_en_mora}. Si algo falla no queda ni el cambio de estado, ni el
 * rastro, ni el aviso: la corrida siguiente las vuelve a encontrar. Vive en su propia clase porque {@code @Transactional}
 * solo tiene efecto cuando la llamada entra por el proxy (invariante 3).
 */
@Service
public class MoraPorVencimiento {

    private final Datos datos;
    private final MoraDeCuotasVencidas mora;

    public MoraPorVencimiento(Datos datos, MoraDeCuotasVencidas mora) {
        this.datos = datos;
        this.mora = mora;
    }

    /** Cuantas cuotas paso a {@code EN_MORA} esta corrida; cero si ya estaban o no vencio ninguna. */
    @Transactional
    public int correr(ContextoSesion ctx) {
        UUID correlacion = UUID.fromString(ctx.traza().id());
        return datos.conContexto(ctx, dsl -> mora.alVencer(dsl, correlacion)).size();
    }
}
