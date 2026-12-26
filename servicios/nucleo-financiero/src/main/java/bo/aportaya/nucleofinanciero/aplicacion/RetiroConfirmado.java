package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.EntradaRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo.SalidaRetiro;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.Evidencia;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-11 · el retiro que pide una persona, con su segundo factor gastado en la MISMA transaccion que crea la orden.
 *
 * <p>Gastarlo antes hacia que el segundo de dos envios simultaneos recibiera «segundo factor invalido» con la orden ya creada:
 * la app lo toma como rechazo, cambia la clave y pide otro retiro. Aca los envios de la misma clave se turnan, y el que llega
 * despues ve la orden y recibe la misma. Si el retiro se rechaza, la evidencia no se pierde.
 */
@Service
public class RetiroConfirmado {

    private static final String PROPOSITO = "RETIRO";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CU11RetirarSaldo retiros;
    private final CuentaBilleteraRepositorio cuentas;
    private final OrdenRetiroRepositorio ordenes;
    private final SegundoFactor segundoFactor;
    private final EvidenciaMfaConsumidaRepositorio consumidas;
    private final Reloj reloj;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public RetiroConfirmado(
            Datos datos,
            PlatformTransactionManager transacciones,
            CU11RetirarSaldo retiros,
            CuentaBilleteraRepositorio cuentas,
            OrdenRetiroRepositorio ordenes,
            SegundoFactor segundoFactor,
            EvidenciaMfaConsumidaRepositorio consumidas,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.retiros = retiros;
        this.cuentas = cuentas;
        this.ordenes = ordenes;
        this.segundoFactor = segundoFactor;
        this.consumidas = consumidas;
        this.reloj = reloj;
    }

    /** {@code pedido} llega sin decir si hubo segundo factor: eso se decide aca. */
    public SalidaRetiro solicitar(EntradaRetiro pedido, String evidencia, ContextoSesion ctx) {
        boolean provista = evidencia != null && !evidencia.isBlank();
        // F1.L4.M17: la evidencia confirma ESTE retiro (cuenta, destino, monto, moneda y clave), no cualquiera.
        Optional<Evidencia> valida = segundoFactor.evidenciaDeRetiro(
                ctx.usuarioId(),
                evidencia,
                new LigaduraDeRetiro(
                        pedido.cuentaBilleteraId(),
                        pedido.instrumentoDestinoId(),
                        pedido.monto(),
                        pedido.claveIdempotencia()));
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            boolean vale = valida.isPresent() && (!esNuevo(dsl, pedido, ctx) || gastar(dsl, valida.get(), ctx));
            return retiros.solicitar(
                    new EntradaRetiro(
                            pedido.claveIdempotencia(),
                            pedido.cuentaBilleteraId(),
                            pedido.monto(),
                            pedido.costo(),
                            pedido.instrumentoDestinoId(),
                            vale,
                            provista,
                            pedido.cotizacionId(),
                            pedido.esOtro()),
                    ctx);
        }));
    }

    /**
     * Toma el candado de la clave y mira si la orden ya existe. Una billetera ajena no llega al candado (no se ocupa el de otra
     * persona): CU-11 la rechaza.
     */
    private boolean esNuevo(DSLContext dsl, EntradaRetiro pedido, ContextoSesion ctx) {
        boolean propia = cuentas.ver(dsl, pedido.cuentaBilleteraId())
                .filter(c -> ctx.usuarioId().equals(c.usuarioId()))
                .isPresent();
        if (!propia) {
            return false;
        }
        // Primero la billetera y despues la clave, como CU-11: al reves, dos envios de la misma clave se traban entre
        // si.
        cuentas.bloquear(dsl, pedido.cuentaBilleteraId());
        ordenes.bloquearIdempotencia(dsl, pedido.cuentaBilleteraId(), pedido.claveIdempotencia());
        return ordenes.porClaveIdempotencia(dsl, pedido.cuentaBilleteraId(), pedido.claveIdempotencia())
                .isEmpty();
    }

    private boolean gastar(DSLContext dsl, Evidencia evidencia, ContextoSesion ctx) {
        return evidencia
                .jti()
                .map(jti -> Datos.comoSistema(
                        dsl,
                        () -> consumidas.consumir(
                                dsl,
                                jti,
                                ctx.usuarioId(),
                                PROPOSITO,
                                reloj.ahora().atOffset(ZoneOffset.UTC))))
                .orElse(true);
    }
}
