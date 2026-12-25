package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.Evidencia;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.ZoneOffset;
import java.util.Optional;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-149 · el segundo factor confirma ESTE retiro del negocio: su billetera, su cuenta bancaria, el importe y la clave. Se
 * valida fuera de la transaccion y se gasta dentro de la que crea la orden, igual que en el retiro de una persona ({@link
 * bo.aportaya.nucleofinanciero.aplicacion.RetiroConfirmado}).
 *
 * <p>{@code aportaya.socios.retiros.exigir-confirmacion-ligada=false} es una convivencia transitoria de los perfiles de prueba:
 * admite la evidencia sin ligar del portal de hoy. Una ligada a otra cosa no vale nunca. En produccion ese valor no arranca.
 */
@Component
public class ConfirmacionDeRetiroDeSocio {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConfirmacionDeRetiroDeSocio.class);

    private final SegundoFactor segundoFactor;
    private final CuentaBilleteraRepositorio cuentas;
    private final OrdenRetiroRepositorio ordenes;
    private final EvidenciaMfaConsumidaRepositorio consumidas;
    private final Reloj reloj;
    private final boolean exigirLigada;
    private final Counter sinLigar;

    public ConfirmacionDeRetiroDeSocio(
            SegundoFactor segundoFactor,
            CuentaBilleteraRepositorio cuentas,
            OrdenRetiroRepositorio ordenes,
            EvidenciaMfaConsumidaRepositorio consumidas,
            Reloj reloj,
            MeterRegistry metricas,
            @Value("${aportaya.socios.retiros.exigir-confirmacion-ligada:true}") boolean exigirLigada) {
        this.segundoFactor = segundoFactor;
        this.cuentas = cuentas;
        this.ordenes = ordenes;
        this.consumidas = consumidas;
        this.reloj = reloj;
        this.exigirLigada = exigirLigada;
        this.sinLigar =
                Counter.builder("retiro_de_socio_sin_confirmacion_ligada_total").register(metricas);
        if (!exigirLigada) {
            BITACORA.warn(
                    "SOCIOS_RETIRO_EXIGIR_LIGADO=false: el retiro del negocio admite un codigo que no dice importe ni"
                            + " destino. Solo para un perfil de prueba.");
        }
    }

    /** Fuera de la transaccion: puede llamar a otro servicio. Vacio si la evidencia no vale para este retiro. */
    Optional<Evidencia> validar(LigaduraDeRetiro retiro, String evidencia, ContextoSesion ctx) {
        if (evidencia == null || evidencia.isBlank()) {
            return Optional.empty();
        }
        var ligada = segundoFactor.evidenciaPara(ctx.usuarioId(), evidencia, retiro);
        if (ligada.isPresent() || exigirLigada || !segundoFactor.verificado(ctx.usuarioId(), evidencia)) {
            return ligada;
        }
        sinLigar.increment();
        return Optional.of(new Evidencia(Optional.empty()));
    }

    /**
     * Dentro de la transaccion de la orden: gasta la evidencia solo si el retiro es nuevo. Repetir la clave devuelve la misma
     * orden sin pedir otro codigo, y un retiro rechazado deshace el gasto junto con lo demas.
     */
    boolean gastar(DSLContext dsl, LigaduraDeRetiro retiro, Evidencia evidencia, ContextoSesion ctx) {
        return Datos.comoSistema(dsl, () -> {
            // Primero la billetera y despues la clave, como CU-11: al reves, dos envios de la misma clave se traban
            // entre si.
            cuentas.bloquear(dsl, retiro.cuentaId());
            ordenes.bloquearIdempotencia(dsl, retiro.cuentaId(), retiro.clave());
            boolean repetido = ordenes.porClaveIdempotencia(dsl, retiro.cuentaId(), retiro.clave())
                    .isPresent();
            return repetido
                    || evidencia
                            .jti()
                            .map(jti -> consumidas.consumir(
                                    dsl,
                                    jti,
                                    ctx.usuarioId(),
                                    retiro.proposito().name(),
                                    reloj.ahora().atOffset(ZoneOffset.UTC)))
                            .orElse(true);
        });
    }
}
