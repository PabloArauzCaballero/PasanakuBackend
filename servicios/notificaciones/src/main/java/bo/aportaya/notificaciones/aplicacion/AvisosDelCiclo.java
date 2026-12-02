package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * B-42 · los eventos del ciclo central que se convierten en avisos. Lo llama el borde de Kafka
 * ({@code consumo.ConsumidorDeAvisosDelCicloKafka}); cada metodo es UNA transaccion: la marca de consumido
 * ({@code evento_consumido}, por {@code event_id}) y los avisos se confirman juntos o no se confirma nada. El mismo
 * evento dos veces deja un solo efecto (regla 98.3.4).
 *
 * <p><b>El aporte «acreditado» se avisa cuando el MAYOR lo aplico</b>, no cuando aportes lo cobro (regla 91.3): aportes
 * marca la obligacion {@code PAGADA} antes de que nucleo-financiero mueva el dinero, y si no hay saldo la compensa. Por
 * eso hay dos pasos, con el pago como clave del hecho:
 * <ol>
 *   <li>{@code aportes.aporte_cobrado} (trae al usuario que paga) → se PREPARA el aviso en {@code CREADA}, sin bandeja
 *       ni envio.
 *   <li>{@code nucleo_financiero.aporte_aplicado} → se CONFIRMA: pasa las puertas de CU-80 y entra a {@code cola_envio}.
 *       {@code nucleo_financiero.aporte_no_aplicado} → se CANCELA.
 * </ol>
 * Si el aplicado llega antes que el cobrado (topicos distintos, sin orden entre si), no hay nada preparado: se lanza
 * {@link AvisoTodaviaSinPreparar}, el contenedor reintenta con espera y, agotado, el mensaje queda en la cola muerta.
 */
@Service
public class AvisosDelCiclo {

    public static final String APORTE_ACREDITADO = "APORTE_ACREDITADO";
    static final String CONSUMIDOR_COBRADO = "notificaciones.aporte_cobrado";
    static final String CONSUMIDOR_APLICADO = "notificaciones.aporte_aplicado";
    static final String CONSUMIDOR_NO_APLICADO = "notificaciones.aporte_no_aplicado";

    /** Los canales encendidos por omision, en orden estable: un aviso por cada uno (CU-80 decide si sale). */
    private static final List<Canal> CANALES = Canal.encendidosPorOmision().stream()
            .sorted(Comparator.comparing(Canal::name))
            .toList();

    private final Datos datos;
    private final Consumidos consumidos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;

    public AvisosDelCiclo(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
    }

    @Transactional
    public Resultado alCobrarAporte(AporteCobrado cobro, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, cobro.eventoId(), CONSUMIDOR_COBRADO)) {
                return Resultado.YA_PROCESADO;
            }
            UUID evento = notificaciones
                    .eventoPorTipo(dsl, APORTE_ACREDITADO)
                    .orElseThrow(() -> new IllegalStateException(
                            "El catalogo no tiene el evento notificable " + APORTE_ACREDITADO + " activo"));
            var variables = VariablesDelAviso.aporteAcreditado(cobro.monto(), cobro.moneda(), cobro.pagoId());
            int preparados = 0;
            for (Canal canal : CANALES) {
                var entrada = new EntradaDespacho(
                        evento,
                        cobro.usuarioId(),
                        canal.name(),
                        APORTE_ACREDITADO + "_" + canal.name(),
                        variables,
                        false,
                        claveDelHecho(cobro.pagoId()) + canal.name());
                if (cu80.prepararEn(dsl, entrada, ctx).isPresent()) {
                    preparados++;
                }
            }
            return preparados > 0 ? Resultado.PREPARADO : Resultado.SIN_AVISO;
        });
    }

    @Transactional
    public Resultado alAplicarAporte(AporteAplicado aplicado, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, aplicado.eventoId(), CONSUMIDOR_APLICADO)) {
                return Resultado.YA_PROCESADO;
            }
            String hecho = claveDelHecho(aplicado.pagoId());
            if (notificaciones.cuantasDe(dsl, hecho) == 0) {
                // Se deshace tambien la marca de consumido: el reintento lo vuelve a intentar entero.
                throw new AvisoTodaviaSinPreparar(aplicado.pagoId());
            }
            cu80.confirmarEn(dsl, hecho, ctx);
            return Resultado.CONFIRMADO;
        });
    }

    @Transactional
    public Resultado alNoAplicarAporte(AporteAplicado noAplicado, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, noAplicado.eventoId(), CONSUMIDOR_NO_APLICADO)) {
                return Resultado.YA_PROCESADO;
            }
            cu80.cancelarEn(dsl, claveDelHecho(noAplicado.pagoId()));
            return Resultado.CANCELADO;
        });
    }

    /** {@code APORTE_ACREDITADO:<pagoId>:} — el prefijo de las claves de deduplicacion de los avisos de ese pago. */
    static String claveDelHecho(UUID pagoId) {
        return APORTE_ACREDITADO + ":" + pagoId + ":";
    }

    public enum Resultado {
        PREPARADO,
        SIN_AVISO,
        CONFIRMADO,
        CANCELADO,
        YA_PROCESADO
    }

    /** {@code aportes.aporte_cobrado}: lo que el aviso necesita, nada mas (regla 90.2.8, respuesta minima). */
    public record AporteCobrado(UUID eventoId, UUID pagoId, UUID usuarioId, BigDecimal monto, String moneda) {}

    /** {@code nucleo_financiero.aporte_aplicado} / {@code aporte_no_aplicado}: solo el pago identifica el hecho. */
    public record AporteAplicado(UUID eventoId, UUID pagoId) {}

    /**
     * El mayor aplico un pago cuyo cobro todavia no llego a notificaciones. Es reintentable a proposito (NO es
     * {@link IllegalArgumentException}, que la plataforma manda directo a la cola muerta).
     */
    public static final class AvisoTodaviaSinPreparar extends IllegalStateException {
        public AvisoTodaviaSinPreparar(UUID pagoId) {
            super("El aporte aplicado del pago " + pagoId + " llego antes que su cobro: se reintenta");
        }
    }
}
