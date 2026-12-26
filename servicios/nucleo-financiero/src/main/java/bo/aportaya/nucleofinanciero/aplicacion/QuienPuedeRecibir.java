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
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Si la otra persona puede recibir ese importe ahora (AP-CU12-03).
 *
 * <p>Quien envia recibe siempre el mismo codigo y el mismo texto, sea porque la billetera no esta operativa, porque pasaria su
 * saldo maximo (condicion 92), porque su nivel no tiene uno configurado o porque ya se probo demasiadas veces: lo que tiene, su
 * nivel y su estado son de la otra persona. Los rechazos se cuentan por quien envia y billetera; pasado el tope se rechaza todo
 * por un rato, para que probar importes no sirva para averiguar cuanto tiene. Repetir la misma transferencia (misma clave) cuenta
 * una vez y contesta lo mismo que la primera.
 */
@Component
public class QuienPuedeRecibir {

    private final SaldoMaximoDeBilletera saldoMaximo;
    private final RechazoDeRecepcionRepositorio rechazos;
    private final Datos datos;
    private final TransactionTemplate entera;
    private final TransactionTemplate deshacible;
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
        this.entera = new TransactionTemplate(transacciones);
        this.deshacible = new TransactionTemplate(transacciones);
        this.deshacible.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
        this.maximoDeRechazos = maximoDeRechazos;
        this.ventana = ventana;
        this.reloj = reloj;
    }

    /**
     * Un intento de transferir, en su transaccion. Si el destino no puede recibir se deshace TODO lo que hizo, tambien la
     * confirmacion gastada, y queda solo el rechazo anotado: la misma transaccion y la misma conexion, asi un pico de rechazos no
     * espera conexiones que tienen otros rechazos. Los intentos de una persona se turnan: el segundo ve el rechazo del primero.
     */
    <T> T anotandoElRechazo(ContextoSesion ctx, Supplier<T> intento) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException(
                    "Un intento de transferir abre su propia transaccion: el rechazo se perderia");
        }
        var rechazo = new AtomicReference<NoPuedeRecibir>();
        T salida = entera.execute(t -> {
            datos.conContexto(ctx, dsl -> {
                rechazos.turnar(dsl, ctx.usuarioId());
                return null;
            });
            try {
                return deshacible.execute(parte -> intento.get());
            } catch (NoPuedeRecibir e) {
                rechazo.set(e);
                if (e.nuevo) {
                    datos.conContexto(
                            ctx,
                            dsl -> Datos.comoSistema(dsl, () -> {
                                rechazos.anotar(dsl, ctx.usuarioId(), e.cuentaDestinoId, e.huella, ahora());
                                return null;
                            }));
                }
                return null;
            }
        });
        if (rechazo.get() != null) {
            throw rechazo.get();
        }
        return salida;
    }

    /** {@code destino} ya esta tomada. {@code huella} identifica esta transferencia y no otra: clave, billeteras e importe. */
    public void exigir(DSLContext dsl, Cuenta destino, Dinero monto, String huella, ContextoSesion ctx) {
        // Con rol de sistema: ni los rechazos ni lo que tiene la otra persona son visibles para quien envia (B8).
        var anotados = Datos.comoSistema(
                dsl, () -> rechazos.huellasDesde(dsl, ctx.usuarioId(), destino.id(), ahora().minus(ventana)));
        boolean repetido = anotados.contains(huella);
        boolean yaProboDemasiado = anotados.size() >= maximoDeRechazos;
        // Se mide siempre, tambien si ya se sabe que no: todos los rechazos hacen el mismo trabajo.
        boolean leEntra = Datos.comoSistema(dsl, () -> saldoMaximo.leEntra(dsl, destino, monto));
        if (destino.operativa() && leEntra && !repetido && !yaProboDemasiado) {
            return;
        }
        throw new NoPuedeRecibir(destino.id(), huella, !repetido && !yaProboDemasiado);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    /** Lo que falta anotar viaja con el rechazo; hacia afuera es el de siempre. */
    private static final class NoPuedeRecibir extends ErrorDeNegocio {

        private static final long serialVersionUID = 1L;

        private final transient UUID cuentaDestinoId;
        private final transient String huella;
        private final boolean nuevo;

        private NoPuedeRecibir(UUID cuentaDestinoId, String huella, boolean nuevo) {
            super(
                    CodigoError.de(12, 3),
                    "Esa persona no puede recibir ese importe por ahora. No se movio nada de tu saldo.");
            this.cuentaDestinoId = cuentaDestinoId;
            this.huella = huella;
            this.nuevo = nuevo;
        }
    }
}
