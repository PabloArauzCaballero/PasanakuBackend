package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-21 · antes de pagar una cuota con saldo, se comprueba que alcance.
 *
 * <p>El cobro se registra aca y la plata la mueve despues {@code nucleo-financiero}. Sin esta pregunta, con Bs 99,99 se pagaba
 * una cuota de Bs 100: la persona leia «pagada», nucleo no podia debitar y el pago se deshacia solo, sin que nadie se lo
 * dijera. No reemplaza al control de nucleo: si el saldo se gasta justo despues, su rechazo sigue compensando el pago.
 *
 * <p>Se pregunta FUERA de la transaccion del cobro (invariante 6). Sin respuesta no se cobra.
 */
@Component
public class SaldoParaLaCuota {

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final ObligacionRepositorio obligaciones;
    private final PagoRepositorio pagos;
    private final SaldoDeQuienPaga saldos;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public SaldoParaLaCuota(
            Datos datos,
            PlatformTransactionManager transacciones,
            ObligacionRepositorio obligaciones,
            PagoRepositorio pagos,
            SaldoDeQuienPaga saldos) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.obligaciones = obligaciones;
        this.pagos = pagos;
        this.saldos = saldos;
    }

    public void exigirQueAlcance(String clave, UUID obligacionId, ContextoSesion ctx) {
        Optional<Dinero> porPagar = pendienteSinPagar(clave, obligacionId, ctx);
        if (porPagar.isEmpty()) {
            return;
        }
        Dinero pendiente = porPagar.get();
        Dinero disponible = saldos.disponible(pendiente.moneda())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(21, 15),
                        "No pudimos comprobar tu saldo en este momento. No se te cobro nada: volve a intentar en un"
                                + " momento."));
        // El saldo que informa nucleo todavia incluye lo que esta persona ya mando a pagar y no se debito.
        Dinero comprometido = lectura.execute(t ->
                datos.conContexto(ctx, dsl -> enProceso.comprometidoPor(dsl, ctx.usuarioId(), pendiente.moneda())));
        if (!disponible.esMenorQue(pendiente.mas(comprometido))
                || pendienteSinPagar(clave, obligacionId, ctx).isEmpty()) {
            // O alcanza, o mientras se preguntaba el saldo otro toque pago ESTA cuota: lo que falta es la plata de ese
            // mismo pago.
            // El cobro devuelve el original, o dice que ya esta en proceso si era con otra clave.
            return;
        }
        if (disponible.esMenorQue(pendiente)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 3), "Tu saldo no alcanza para pagar esta cuota. No se te cobro nada.");
        }
        throw new ErrorDeNegocio(
                CodigoError.de(21, 19),
                "Tenes otro pago en proceso y tu saldo no alcanza para los dos. No se te cobro esta cuota: espera a que el"
                        + " otro se confirme.");
    }

    /** Vacio si esa clave ya la pago (se devuelve el original), o si no hay nada que cobrar o ya hay un pago en proceso. */
    private Optional<Dinero> pendienteSinPagar(String clave, UUID obligacionId, ContextoSesion ctx) {
        return lectura.execute(t -> datos.conContexto(
                ctx,
                dsl -> pagos.porClaveIdempotencia(dsl, obligacionId, clave).isPresent()
                                || enProceso.hayEn(dsl, obligacionId)
                        ? Optional.<Dinero>empty()
                        : obligaciones
                                .ver(dsl, obligacionId)
                                .map(o -> o.saldo().pendiente())
                                .filter(p -> !p.esCero())));
    }
}
