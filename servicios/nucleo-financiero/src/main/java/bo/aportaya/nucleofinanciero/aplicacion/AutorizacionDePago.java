package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.Evidencia;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.ZoneOffset;
import java.util.Optional;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * El UNICO lugar que decide si una persona confirmo con su segundo factor el acto que mueve su saldo: pagar por QR,
 * transferir o comprar (decision del usuario, 2026-12-25: siempre, sin importar el monto).
 *
 * <p>Quien mueve la plata pide un {@link Permiso}, que solo se obtiene aca. Se valida antes de la transaccion y se gasta
 * dentro de ella, junto con el movimiento: un acto que no ocurre no le quema la evidencia a nadie, y uno que ocurre no la
 * deja usable. Un reintento de algo ya hecho no llega aca: devuelve el original.
 *
 * <p>Los dos interruptores son para que convivan versiones en los ambientes de prueba mientras se actualizan la app y
 * publicidad. Solo perdonan la AUSENCIA: una evidencia presente se valida siempre. En produccion no se pueden apagar ({@code
 * GuardiaDeSimulaciones}). Son transitorios: se borran cuando la app que confirma y la publicidad que transporta la evidencia
 * esten desplegadas en todos los ambientes.
 */
@Service
public class AutorizacionDePago {

    private static final Logger BITACORA = LoggerFactory.getLogger(AutorizacionDePago.class);

    private final SegundoFactor segundoFactor;
    private final EvidenciaMfaConsumidaRepositorio consumidas;
    private final Reloj reloj;
    private final boolean exigirEnTransferencia;
    private final boolean exigirEnCompra;

    public AutorizacionDePago(
            SegundoFactor segundoFactor,
            EvidenciaMfaConsumidaRepositorio consumidas,
            Reloj reloj,
            @Value("${aportaya.transferencia.exigir-segundo-factor:true}") boolean exigirEnTransferencia,
            @Value("${aportaya.compra.exigir-segundo-factor:true}") boolean exigirEnCompra,
            MeterRegistry medidor) {
        this.segundoFactor = segundoFactor;
        this.consumidas = consumidas;
        this.reloj = reloj;
        this.exigirEnTransferencia = exigirEnTransferencia;
        this.exigirEnCompra = exigirEnCompra;
        avisar(medidor, Proposito.TRANSFERENCIA, exigirEnTransferencia);
        avisar(medidor, Proposito.COMPRA, exigirEnCompra);
    }

    /** Un interruptor apagado se dice al arrancar y se ve en una metrica: nadie lo descubre leyendo la configuracion. */
    private static void avisar(MeterRegistry medidor, Proposito acto, boolean exigido) {
        Gauge.builder("segundo_factor_exigido", () -> exigido ? 1 : 0)
                .description("1 si el acto exige segundo factor; 0 si el interruptor de convivencia esta apagado")
                .tag("acto", acto.name())
                .register(medidor);
        if (!exigido) {
            BITACORA.warn(
                    "SEGUNDO FACTOR APAGADO para {}: se admite sin confirmar. Solo por convivencia de versiones en un"
                            + " ambiente de prueba; se quita cuando la app y publicidad esten desplegadas.",
                    acto);
        }
    }

    Permiso exigir(LigaduraDeRetiro acto, Optional<String> evidenciaMfa, ContextoSesion ctx) {
        var factor = evidenciaMfa.filter(e -> !e.isBlank());
        if (factor.isEmpty()) {
            if (obligatorio(acto.proposito())) {
                throw new ErrorDeNegocio(
                        requerido(acto.proposito()), "Confirma con tu segundo factor. No se movio nada de tu saldo.");
            }
            return new Permiso(new Evidencia(Optional.empty()), acto);
        }
        return new Permiso(
                segundoFactor
                        .evidenciaPara(ctx.usuarioId(), factor.get(), acto)
                        .orElseThrow(() -> invalida(acto.proposito())),
                acto);
    }

    /** En la transaccion del movimiento, ya tomado el candado de la clave. {@code ejecuta} se arma con lo leido adentro. */
    void gastar(DSLContext dsl, Permiso permiso, LigaduraDeRetiro ejecuta, ContextoSesion ctx) {
        String proposito = ejecuta.proposito().name();
        boolean vale = ejecuta.equals(permiso.acto)
                && permiso.evidencia
                        .jti()
                        .map(jti -> Datos.comoSistema(
                                dsl,
                                () -> consumidas.consumir(
                                        dsl,
                                        jti,
                                        ctx.usuarioId(),
                                        proposito,
                                        reloj.ahora().atOffset(ZoneOffset.UTC))))
                        .orElse(true);
        if (!vale) {
            throw invalida(ejecuta.proposito());
        }
    }

    private boolean obligatorio(Proposito proposito) {
        return switch (proposito) {
            case TRANSFERENCIA -> exigirEnTransferencia;
            case COMPRA -> exigirEnCompra;
            case PAGO_QR, RETIRO, COMPRA_EN_MERCADO -> true;
        };
    }

    private static CodigoError requerido(Proposito proposito) {
        return aparta(proposito) ? CodigoError.de(13, 12) : CodigoError.de(12, 15);
    }

    /** Las dos compras apartan saldo (CU-13); lo demas lo mueve en el acto (CU-12). */
    private static boolean aparta(Proposito proposito) {
        return proposito == Proposito.COMPRA || proposito == Proposito.COMPRA_EN_MERCADO;
    }

    private static ErrorDeNegocio invalida(Proposito proposito) {
        return new ErrorDeNegocio(
                aparta(proposito) ? CodigoError.de(13, 13) : CodigoError.de(12, 16),
                "Esa confirmacion no vale para esto: vencio, ya se uso o era para otra cosa. No se movio nada de tu saldo.");
    }

    /** Prueba de que un acto concreto se confirmo. Sin constructor visible: solo {@link #exigir} lo entrega. */
    static final class Permiso {
        private final Evidencia evidencia;
        private final LigaduraDeRetiro acto;

        private Permiso(Evidencia evidencia, LigaduraDeRetiro acto) {
            this.evidencia = evidencia;
            this.acto = acto;
        }
    }
}
