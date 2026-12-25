package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-21 · la persona paga su cuota con saldo, y lo confirma siempre con su segundo factor.
 *
 * <p>El importe confirmado es el pendiente que lee el servidor, y es el que se cobra: si cambio entre la confirmacion y el cobro,
 * {@link CU21PagarConSaldo} lo rechaza. Un pago ya hecho con la misma clave se devuelve sin pedir nada. El pago automatico no
 * pasa por aca: la persona lo confirmo al encenderlo ({@link PagoAutomaticoDeLaPersona}).
 */
@Service
public class PagarCuotaConfirmada {

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final ObligacionRepositorio obligaciones;
    private final PagoRepositorio pagos;
    private final CU21PagarConSaldo cobro;
    private final ConfirmacionDePago confirmaciones;
    private final SaldoParaLaCuota saldos;

    public PagarCuotaConfirmada(
            Datos datos,
            PlatformTransactionManager transacciones,
            ObligacionRepositorio obligaciones,
            PagoRepositorio pagos,
            CU21PagarConSaldo cobro,
            ConfirmacionDePago confirmaciones,
            SaldoParaLaCuota saldos) {
        this.saldos = saldos;
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.obligaciones = obligaciones;
        this.pagos = pagos;
        this.cobro = cobro;
        this.confirmaciones = confirmaciones;
    }

    public CU21CobrarAporte.SalidaCobro pagar(
            String clave,
            UUID obligacionId,
            Optional<ConfirmacionDePago.Presentada> confirmacion,
            boolean periodoAbierto,
            Optional<HechosDeGrupos.Rotulo> rotulo,
            Optional<Instant> participaDesde,
            ContextoSesion ctx) {
        // Antes que la confirmacion: sin saldo no se gasta el segundo factor de la persona.
        saldos.exigirQueAlcance(clave, obligacionId, ctx);
        Optional<Dinero> porConfirmar = pendienteSinPagar(clave, obligacionId, ctx);
        porConfirmar
                .filter(p -> !p.esCero())
                .ifPresent(p ->
                        confirmaciones.exigirParaLaCuota(obligacionId, p, clave, confirmacion, participaDesde, ctx));
        return cobro.pagarConSaldo(clave, obligacionId, porConfirmar, periodoAbierto, rotulo, ctx);
    }

    /** Vacio si esa clave ya pago esta obligacion. Una sin pendiente llega como cero: la rechaza el cobro. */
    private Optional<Dinero> pendienteSinPagar(String clave, UUID obligacionId, ContextoSesion ctx) {
        return transaccion.execute(t -> datos.conContexto(
                ctx,
                dsl -> pagos.porClaveIdempotencia(dsl, obligacionId, clave).isPresent()
                        ? Optional.empty()
                        : obligaciones.ver(dsl, obligacionId).map(o -> o.saldo().pendiente())));
    }
}
