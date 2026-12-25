package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.ActoConfirmado;
import bo.aportaya.aportes.dominio.LigaduraDePago;
import bo.aportaya.aportes.dominio.SegundoFactorDePago;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * La persona confirma con su segundo factor lo que va a sacar plata de su saldo (decision del usuario, 2026-12-25: siempre, sin
 * importar el monto).
 *
 * <p>El interruptor solo perdona que FALTE, y solo en perfiles de prueba, mientras la app no la manda ({@code
 * GuardiaDeConfirmacionDePago}). Es transitorio.
 */
@Component
public class ConfirmacionDePago {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConfirmacionDePago.class);

    private final SegundoFactorDePago segundoFactor;
    private final boolean exigir;

    public ConfirmacionDePago(
            SegundoFactorDePago segundoFactor,
            @Value("${aportaya.pago-con-saldo.exigir-segundo-factor:true}") boolean exigir,
            MeterRegistry medidor) {
        this.segundoFactor = segundoFactor;
        this.exigir = exigir;
        for (ActoConfirmado acto : ActoConfirmado.values()) {
            Gauge.builder("segundo_factor_exigido", () -> exigir ? 1 : 0)
                    .description("1 si el acto exige segundo factor; 0 si el interruptor de convivencia esta apagado")
                    .tag("acto", acto.name())
                    .register(medidor);
        }
        if (!exigir) {
            BITACORA.warn("SEGUNDO FACTOR APAGADO para pagar cuotas con saldo: se admite sin confirmar. Solo por"
                    + " convivencia de versiones en un ambiente de prueba.");
        }
    }

    /**
     * La cuota se puede pagar en la espera que sigue a recuperar la clave, si la persona ya estaba en ese grupo: si no, caeria en
     * mora. En uno al que entro despues, no: quien tomo la cuenta podria meterla en un grupo suyo y pagarse. Sin la fecha, tampoco.
     */
    void exigirParaLaCuota(
            UUID obligacionId,
            Dinero importe,
            String clave,
            Optional<Presentada> presentada,
            Optional<Instant> participaDesde,
            ContextoSesion ctx) {
        var recuperada = confirmar(ActoConfirmado.PAGO_CUOTA, obligacionId, importe, clave, presentada, ctx)
                .flatMap(SegundoFactorDePago.Confirmacion::claveRecuperadaEn);
        if (recuperada.isPresent()
                && participaDesde.filter(d -> d.isBefore(recuperada.get())).isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(21, 17),
                    "Recuperaste tu clave hace poco, y a este grupo entraste despues o no pudimos comprobarlo. Vas a poder"
                            + " pagar cuando termine la espera de 24 horas. No se te cobro nada.");
        }
    }

    /** @return cuando se confirmo; vacio si falta y el interruptor lo perdona. */
    Optional<Instant> exigir(
            ActoConfirmado acto,
            UUID destino,
            Dinero importe,
            String clave,
            Optional<Presentada> presentada,
            ContextoSesion ctx) {
        var confirmada = confirmar(acto, destino, importe, clave, presentada, ctx);
        // identidad no firma esto durante la espera; si igual llegara, no vale.
        if (confirmada
                .flatMap(SegundoFactorDePago.Confirmacion::claveRecuperadaEn)
                .isPresent()) {
            throw noVale();
        }
        return confirmada.map(SegundoFactorDePago.Confirmacion::cuando);
    }

    private Optional<SegundoFactorDePago.Confirmacion> confirmar(
            ActoConfirmado acto,
            UUID destino,
            Dinero importe,
            String clave,
            Optional<Presentada> presentada,
            ContextoSesion ctx) {
        if (presentada.isEmpty()) {
            if (exigir) {
                throw new ErrorDeNegocio(
                        CodigoError.de(21, 13), "Confirma con tu segundo factor. No se te cobro nada.");
            }
            return Optional.empty();
        }
        var p = presentada.get();
        if (p.cuentaBilleteraId() == null || p.evidenciaMfa() == null) {
            throw noVale();
        }
        var ligadura = new LigaduraDePago(acto, p.cuentaBilleteraId(), destino, importe, clave);
        return Optional.of(segundoFactor
                .confirmacion(ctx.usuarioId(), p.evidenciaMfa(), ligadura)
                .orElseThrow(ConfirmacionDePago::noVale));
    }

    static ErrorDeNegocio noVale() {
        return new ErrorDeNegocio(
                CodigoError.de(21, 14),
                "Esa confirmacion no vale para esto: vencio, era para otra cosa o cambio lo que debes. No se te cobro"
                        + " nada.");
    }

    public record Presentada(UUID cuentaBilleteraId, String evidenciaMfa) {

        /** Lo que llego en el cuerpo. Sin ningun campo es «sin confirmar»; con uno solo, una confirmacion que no vale. */
        public static Optional<Presentada> de(UUID cuentaBilleteraId, String evidenciaMfa) {
            return cuentaBilleteraId == null && evidenciaMfa == null
                    ? Optional.empty()
                    : Optional.of(new Presentada(cuentaBilleteraId, evidenciaMfa));
        }

        /** Sin la evidencia: es un token firmado de la persona y no va a ningun log. */
        @Override
        public String toString() {
            return "Presentada[cuentaBilleteraId=" + cuentaBilleteraId + "]";
        }
    }
}
