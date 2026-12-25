package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio.Cuenta;
import bo.aportaya.nucleofinanciero.infraestructura.RechazoDeRecepcionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Si la otra persona puede recibir ese importe ahora (AP-CU12-03).
 *
 * <p>Quien envia recibe siempre el mismo codigo y el mismo texto, sea porque la billetera no esta operativa, porque pasaria su
 * saldo maximo (condicion 92), porque su nivel no tiene uno configurado o porque ya se probo demasiadas veces: lo que tiene, su
 * nivel y su estado son de la otra persona. Los rechazos se cuentan por quien envia y billetera; pasado el tope se rechaza todo
 * por un rato, para que probar importes no sirva para averiguar cuanto tiene.
 */
@Component
public class QuienPuedeRecibir {

    private final SaldoMaximoDeBilletera saldoMaximo;
    private final RechazoDeRecepcionRepositorio rechazos;
    private final Datos datos;
    private final TransactionTemplate aparte;
    private final int maximoDeRechazos;
    private final Duration ventana;
    private final Reloj reloj;

    public QuienPuedeRecibir(
            SaldoMaximoDeBilletera saldoMaximo,
            RechazoDeRecepcionRepositorio rechazos,
            Datos datos,
            PlatformTransactionManager transacciones,
            @Value("${aportaya.transferencia.rechazos-maximos}") int maximoDeRechazos,
            @Value("${aportaya.transferencia.ventana-de-rechazos}") Duration ventana,
            Reloj reloj) {
        if (maximoDeRechazos < 1 || ventana.isZero() || ventana.isNegative()) {
            throw new IllegalStateException(
                    "El tope de rechazos de una transferencia y su ventana son mayores que cero");
        }
        this.saldoMaximo = saldoMaximo;
        this.rechazos = rechazos;
        this.datos = datos;
        this.aparte = new TransactionTemplate(transacciones);
        this.aparte.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.maximoDeRechazos = maximoDeRechazos;
        this.ventana = ventana;
        this.reloj = reloj;
    }

    /** {@code destino} ya esta tomada: dos intentos a la misma billetera se turnan y el segundo ve el rechazo del primero. */
    public void exigir(DSLContext dsl, Cuenta destino, Dinero monto, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        // Con rol de sistema: ni los rechazos ni lo que tiene la otra persona son visibles para quien envia (B8).
        boolean yaProboDemasiado =
                Datos.comoSistema(dsl, () -> rechazos.desde(dsl, ctx.usuarioId(), destino.id(), ahora.minus(ventana)))
                        >= maximoDeRechazos;
        // Se mide siempre, tambien si ya se sabe que no: todos los rechazos hacen el mismo trabajo.
        boolean leEntra = Datos.comoSistema(dsl, () -> saldoMaximo.leEntra(dsl, destino, monto));
        if (destino.operativa() && leEntra && !yaProboDemasiado) {
            return;
        }
        if (!yaProboDemasiado) {
            // En su propia transaccion: el rechazo deshace la de la transferencia y la cuenta tiene que quedar.
            aparte.executeWithoutResult(t -> datos.conContexto(
                    ctx,
                    propia -> Datos.comoSistema(propia, () -> {
                        rechazos.anotar(propia, ctx.usuarioId(), destino.id(), ahora);
                        return null;
                    })));
        }
        throw new ErrorDeNegocio(
                CodigoError.de(12, 3),
                "Esa persona no puede recibir ese importe por ahora. No se movio nada de tu saldo.");
    }
}
