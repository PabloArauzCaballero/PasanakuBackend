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
    /** Marca por pago en {@code evento_consumido} (id = pagoId): el cobro de ese pago ya se vio. */
    static final String MARCA_PAGO_VISTO = "notificaciones.pago_cobrado_visto";
    /** Marca por pago (id = pagoId): ese pago ya se miro como posible conversion de una campana push. */
    static final String MARCA_CONVERSION = "notificaciones.conversion_de_campana";
    /** El unico tipo de cobro con plantilla de «aporte registrado» (pacto aportes-notificaciones-aporte-cobrado). */
    static final String TIPO_AVISADO = "APORTE_PERIODICO";

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(AvisosDelCiclo.class);

    /** Los canales encendidos por omision, en orden estable: un aviso por cada uno (CU-80 decide si sale). */
    private static final List<Canal> CANALES = Canal.encendidosPorOmision().stream()
            .sorted(Comparator.comparing(Canal::name))
            .toList();

    private final Datos datos;
    private final Consumidos consumidos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;
    private final CU182MedirCampanaPush campanas;

    public AvisosDelCiclo(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            CU182MedirCampanaPush campanas,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
        this.campanas = campanas;
    }

    @Transactional
    public Resultado alCobrarAporte(AporteCobrado cobro, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, cobro.eventoId(), CONSUMIDOR_COBRADO)) {
                return Resultado.YA_PROCESADO;
            }
            // R12-06: «se vio el cobro de este pago», se avise o no. El aplicado decide por esto, no por el conteo.
            consumidos.registrar(dsl, cobro.pagoId(), MARCA_PAGO_VISTO);
            // R12-04: solo el aporte al grupo tiene plantilla de «aporte registrado». Un RECARGO_MORA (va al fondo de
            // garantia) u otro tipo NO se avisa con ese texto: se registra y no sale nada (no hay plantilla aprobada).
            if (cobro.tipo() != null && !TIPO_AVISADO.equals(cobro.tipo())) {
                BITACORA.info(
                        "pago {}: tipo de cobro {} sin aviso aprobado; no se notifica", cobro.pagoId(), cobro.tipo());
                return Resultado.SIN_AVISO_POR_TIPO;
            }
            // B-58 / D-1: sin el grupo y el periodo (aportes v1) no se manda «al grupo (sin dato)». Se registra (la
            // marca del pago ya quedo: su aplicado no se reintenta) y no sale nada.
            if (cobro.rotulo() == null) {
                BITACORA.info("pago {}: cobro sin grupo ni periodo (pacto v1); no se notifica", cobro.pagoId());
                return Resultado.SIN_AVISO_SIN_ROTULO;
            }
            UUID evento = notificaciones
                    .eventoPorTipo(dsl, APORTE_ACREDITADO)
                    .orElseThrow(() -> new IllegalStateException(
                            "El catalogo no tiene el evento notificable " + APORTE_ACREDITADO + " activo"));
            // R12-08: solo los canales que el catalogo permite para este evento (y que estan encendidos).
            List<String> permitidos = notificaciones
                    .evento(dsl, evento)
                    .map(NotificacionRepositorio.Evento::canalesPermitidos)
                    .orElse(List.of());
            var variables = VariablesDelAviso.aporteAcreditado(
                    cobro.monto(),
                    cobro.moneda(),
                    cobro.rotulo().grupoNombre(),
                    cobro.rotulo().periodoNumero(),
                    cobro.pagoId());
            int preparados = 0;
            for (Canal canal : CANALES) {
                if (!permitidos.contains(canal.name())) {
                    continue;
                }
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
            // R12-06: lo que decide es si el cobro de este pago ya llego (marca), no si dejo avisos: un cobro que no
            // correspondia avisar (tipo, baja) deja cero avisos y su aplicado no debe reintentarse para siempre.
            if (!notificaciones.pagoVisto(dsl, aplicado.pagoId(), MARCA_PAGO_VISTO)) {
                // Se deshace tambien la marca de consumido: el reintento lo vuelve a intentar entero.
                throw new AvisoTodaviaSinPreparar(aplicado.pagoId());
            }
            cu80.confirmarEn(dsl, claveDelHecho(aplicado.pagoId()), ctx);
            // CU-182: la conversion se cuenta con el pago ya aplicado en el mayor, y una vez por pago aunque el hecho
            // se
            // re-emita con otro id. Sin aviso preparado no se sabe quien pago: no se cuenta, y no se inventa.
            if (consumidos.registrar(dsl, aplicado.pagoId(), MARCA_CONVERSION)) {
                notificaciones
                        .usuarioDelHecho(dsl, claveDelHecho(aplicado.pagoId()))
                        .ifPresent(usuario -> campanas.convertirAhora(dsl, usuario, "PAGAR_APORTE"));
            }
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
        SIN_AVISO_POR_TIPO,
        SIN_AVISO_SIN_ROTULO,
        CONFIRMADO,
        CANCELADO,
        YA_PROCESADO
    }

    /**
     * {@code aportes.aporte_cobrado}: lo que el aviso necesita, nada mas (regla 90.2.8, respuesta minima). {@code rotulo}
     * es {@code null} si aportes no lo publico (pacto v1).
     */
    public record AporteCobrado(
            UUID eventoId, UUID pagoId, UUID usuarioId, BigDecimal monto, String moneda, String tipo, Rotulo rotulo) {}

    /** B-58 (pacto v2): el grupo y el periodo del cobro, tal como los informo grupos a aportes. */
    public record Rotulo(String grupoNombre, int periodoNumero) {
        public Rotulo {
            if (grupoNombre == null || grupoNombre.isBlank() || periodoNumero < 1) {
                throw new IllegalArgumentException("El rotulo del cobro no es valido");
            }
        }
    }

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
