package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.SaldoDeLaObligacion;
import bo.aportaya.aportes.infraestructura.CuotasDelRetiradoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-19 y CU-21 (compensacion) · un pago que se devuelve (reembolso aprobado) o que no se aplico (compensacion) deja de
 * contar para su cuota: se resta de lo pagado y la cuota vuelve a deberse por ese importe. Si con eso queda impaga con la
 * gracia vencida, la transicion a {@code EN_MORA} —con su rastro y su unico aviso {@code aportes.cuota_en_mora}— la hace
 * {@link MoraDeCuotasVencidas}, el unico punto que escribe ese estado (R19-07). Todo en la transaccion de quien llama, que
 * ya tiene el candado de la cuota.
 */
@Component
public class DevolucionDeUnPago {

    private final ObligacionRepositorio obligaciones;
    private final MoraDeCuotasVencidas mora;
    private final CuotasDelRetiradoRepositorio retirados = new CuotasDelRetiradoRepositorio();

    public DevolucionDeUnPago(ObligacionRepositorio obligaciones, MoraDeCuotasVencidas mora) {
        this.obligaciones = obligaciones;
        this.mora = mora;
    }

    /** El estado con el que queda la cuota {@code obligacion} (bloqueada) sin {@code monto} de lo pagado. */
    public String quitar(DSLContext dsl, Obligacion obligacion, Dinero monto, String disparador, UUID correlationId) {
        var saldoDespues = new SaldoDeLaObligacion.Estado(
                obligacion.saldo().esperado(),
                obligacion.saldo().pagado().menos(monto),
                obligacion.saldo().condonado(),
                obligacion.saldo().cubiertoPorGarantia());
        String estadoSinMora = SaldoDeLaObligacion.estadoSinMora(saldoDespues);
        obligaciones.revertirPago(dsl, obligacion.id(), monto, estadoSinMora);
        // Se fue del grupo y se le devolvio: esa cuota no se le vuelve a cobrar. La compensacion no entra: ahi el pago
        // nunca se hizo.
        if (!MoraDeCuotasVencidas.POR_COMPENSACION.equals(disparador)
                && retirados.seRetiro(dsl, obligacion.id(), AnularCuotasDelRetirado.MARCA_DE_RETIRO)
                && retirados.anular(dsl, obligacion.id())) {
            return obligaciones.ver(dsl, obligacion.id()).orElseThrow().estado();
        }
        return mora.alMoverElSaldo(dsl, obligacion.id(), estadoSinMora, disparador, correlationId);
    }
}
