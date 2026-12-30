package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.AvisosPreviosRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-80 · la persona se entera cuando su plata se mueve: recarga, transferencia recibida, retiro (pedido, enviado y
 * fallido), cuenta de retiro nueva, aporte que no quedo o se revirtio, turno que le toco, entrega en espera y cada paso de una compra. Todo sale del evento, sin consultar a nadie.
 *
 * <p>La marca de consumido y los avisos van en UNA transaccion: el mismo evento dos veces deja un solo aviso (98.3.4). El
 * catalogo los declara obligatorios: no los frena la ventana de envio ni una baja.
 *
 * <p><b>Antiguedad.</b> El grupo de consumo lee desde el principio para no perder lo publicado con el servicio apagado.
 * El aviso queda SIEMPRE en la app, con la fecha del hecho; pasada {@code antiguedad-maxima} ya no se manda al telefono ni al
 * correo, porque un «se acredito tu recarga» de hace una semana confunde. Los de seguridad salen igual: enterarse tarde de
 * una cuenta de retiro que nadie registro sigue sirviendo.
 */
@Service
public class AvisosDeMovimientos {

    static final String CONSUMIDOR = "notificaciones.movimientos";
    private static final String ENTREGA_EN_ESPERA = "ENTREGA_EN_ESPERA";
    /** La marca, por periodo, de que el pago ya se pidio. */
    private static final String PAGO_YA_PEDIDO = "notificaciones.pago-de-la-entrega";

    /** La marca, por expediente, de que la medida de cuenta ya se decidio. */
    private static final String MEDIDA_CERRADA = "notificaciones.medida-de-cuenta-cerrada";

    private static final String MEDIDA_ABIERTA = "MEDIDA_DE_CUENTA_ABIERTA";
    private static final String ENTREGA_DESTRABADA = "ENTREGA_DESTRABADA";

    /** A quien le toca cobrar le falta la cuenta, o le falta algo a la cuenta. */
    private static final List<String> FALTA_LA_CUENTA =
            List.of("COBRO_FALTA_CUENTA_ANTES", "COBRO_FALTA_CUENTA", "COBRO_FALTA_CUENTA_RECORDATORIO");

    private static final List<String> COBRO_SIN_CUENTA = Stream.concat(
                    FALTA_LA_CUENTA.stream(), Stream.of("COBRO_CUENTA_SIN_VERIFICAR", "COBRO_CUENTA_EN_ESPERA"))
            .toList();
    /** Avisos que dejan de ser ciertos si antes salio alguno de estos del mismo hecho. */
    private static final Map<String, List<String>> SUPERADOS_POR = Map.of(
            "VENTA_NUEVA",
            List.of("COMPRA_ENTREGADA", "COMPRA_CANCELADA", "COMPRA_DEVUELTA"),
            // «No compres de nuevo» deja de ser cierto cuando la compra ya se resolvio.
            "COMPRA_EN_CONFIRMACION",
            List.of(
                    "COMPRA_CONFIRMADA",
                    "COMPRA_ENTREGADA",
                    "COMPRA_CANCELADA",
                    "COMPRA_DEVUELTA",
                    "COMPRA_REEMBOLSADA",
                    "COMPRA_NO_REALIZADA"),
            "PAGO_SIN_APLICAR",
            List.of("PAGO_APLICADO_DESPUES", "PAGO_DEVUELTO"),
            "RESTRICCION_POR_DEUDA",
            List.of("RESTRICCION_POR_DEUDA_LEVANTADA"),
            MEDIDA_ABIERTA,
            List.of("MEDIDA_DE_CUENTA_CONFIRMADA", "MEDIDA_DE_CUENTA_SIN_EFECTO", "MEDIDA_DE_CUENTA_FIRME"),
            "MORA_APLICADA",
            List.of(
                    "RECARGO_ANULADO",
                    "RECARGO_ANULADO_POR_SUSPENSION",
                    "RECARGO_ANULADO_OTRA_VEZ",
                    "RECARGO_POR_DEVOLVER"),
            // Son dos temas: un «lo quitamos» que llega despues del «vuelve a quedar por pagar» diria lo contrario de
            // lo que pasa.
            "RECARGO_ANULADO",
            List.of("RECARGO_REPUESTO", "RECARGO_ANULADO_OTRA_VEZ"),
            "RECARGO_ANULADO_POR_SUSPENSION",
            List.of("RECARGO_REPUESTO", "RECARGO_ANULADO_OTRA_VEZ"),
            "RECARGO_REPUESTO",
            List.of("RECARGO_ANULADO_OTRA_VEZ"));

    private final Datos datos;
    private final Consumidos consumidos;
    private final AvisoPorTodosSusCanales canales;
    private final AvisosPreviosRepositorio previos;
    private final Reloj reloj;
    private final Duration antiguedadMaxima;
    private final int maximoDeAvisos;

    public AvisosDeMovimientos(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            AvisosPreviosRepositorio previos,
            Reloj reloj,
            @Value("${aportaya.esquema}") String esquema,
            @Value("${aportaya.notificaciones.avisos-de-movimientos.antiguedad-maxima}") Duration antiguedadMaxima,
            @Value("${aportaya.notificaciones.avisos-de-movimientos.max-avisos-por-hecho}") int maximoDeAvisos) {
        if (antiguedadMaxima.isNegative() || antiguedadMaxima.isZero()) {
            throw new IllegalStateException("avisos-de-movimientos.antiguedad-maxima tiene que ser mayor que cero");
        }
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.canales = new AvisoPorTodosSusCanales(notificaciones, cu80);
        this.previos = previos;
        this.reloj = reloj;
        this.antiguedadMaxima = antiguedadMaxima;
        this.maximoDeAvisos = maximoDeAvisos;
    }

    @Transactional
    public Resultado avisar(Movimiento movimiento, ContextoSesion ctx) {
        if (movimiento.avisos().size() > maximoDeAvisos) {
            // Fuera del pacto: no se avisa a medias, va a la cola de fallos.
            throw new IllegalArgumentException("El evento trae mas destinatarios que los que admite el pacto");
        }
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, movimiento.eventoId(), CONSUMIDOR)) {
                return Resultado.YA_PROCESADO;
            }
            if (movimiento.cierraLaMedida()) {
                // Aunque no haya a quien avisar: su apertura todavia puede venir en camino, por otro topico.
                consumidos.registrar(dsl, movimiento.agregadoId(), MEDIDA_CERRADA);
            }
            if (movimiento.avisos().isEmpty()) {
                // Un evento anterior al pacto no dice de quien es: no se adivina.
                return Resultado.SIN_DESTINATARIO;
            }
            if (superado(dsl, movimiento)) {
                return Resultado.SUPERADO;
            }
            boolean viejo = movimiento.ocurridoEn().isBefore(reloj.ahora().minus(antiguedadMaxima));
            movimiento.avisos().forEach(aviso -> canales.despachar(dsl, movimiento.agregadoId(), aviso, viejo, ctx));
            return viejo ? Resultado.AVISADO_TARDE : Resultado.AVISADO;
        });
    }

    /**
     * «Tenes una venta por entregar» que llega tarde (un reintento) no puede salir si esa compra ya se entrego, se cancelo o
     * vencio: el negocio entregaria algo que nadie le paga. Tampoco «lo estamos resolviendo» de un pago ya resuelto, ni una
     * restriccion o un recargo que ya se le quitaron, ni «abrimos una revision» de una medida ya decidida. Los demas avisos valen en cualquier orden.
     */
    private boolean superado(DSLContext dsl, Movimiento movimiento) {
        if (movimiento.avisos().stream().allMatch(a -> ENTREGA_DESTRABADA.equals(a.tipo()))) {
            // Son dos temas: queda anotado por si «en espera» todavia viene en camino.
            consumidos.registrar(dsl, movimiento.agregadoId(), PAGO_YA_PEDIDO);
            // «Te falta la cuenta» que todavia no sono ya no es cierto.
            previos.retirarDeLaCola(dsl, COBRO_SIN_CUENTA, movimiento.agregadoId(), null, ahora());
            // A quien nunca se le dijo que esperaba no se le dice que dejo de esperar.
            return !previos.hayAlguno(dsl, movimiento.agregadoId(), List.of(ENTREGA_EN_ESPERA));
        }
        if (movimiento.avisos().stream().allMatch(a -> "CUENTA_DE_RETIRO_REGISTRADA".equals(a.tipo()))) {
            movimiento
                    .avisos()
                    .forEach(a -> previos.retirarDeLaCola(dsl, FALTA_LA_CUENTA, null, a.usuarioId(), ahora()));
            return false;
        }
        if (movimiento.avisos().stream()
                .allMatch(a -> ENTREGA_EN_ESPERA.equals(a.tipo()) || COBRO_SIN_CUENTA.contains(a.tipo()))) {
            return previos.anotado(dsl, movimiento.agregadoId(), PAGO_YA_PEDIDO);
        }
        if (movimiento.avisos().stream().allMatch(a -> MEDIDA_ABIERTA.equals(a.tipo()))
                && previos.anotado(dsl, movimiento.agregadoId(), MEDIDA_CERRADA)) {
            return true;
        }
        return SUPERADOS_POR.entrySet().stream()
                .anyMatch(e ->
                        movimiento.avisos().stream().allMatch(a -> e.getKey().equals(a.clave()))
                                && previos.hayAlguno(dsl, movimiento.agregadoId(), e.getValue()));
    }

    private java.time.OffsetDateTime ahora() {
        return reloj.ahora().atOffset(java.time.ZoneOffset.UTC);
    }

    public enum Resultado {
        AVISADO,
        SUPERADO,
        /** Paso la antiguedad maxima: queda en la app y solo lo de seguridad sale ademas por fuera. */
        AVISADO_TARDE,
        SIN_DESTINATARIO,
        YA_PROCESADO
    }

    /** Lo que paso, ya con tipos: el borde con Kafka valida y convierte. {@code agregadoId} es la clave del hecho. */
    public record Movimiento(
            UUID eventoId, UUID agregadoId, Instant ocurridoEn, List<Aviso> avisos, boolean cierraLaMedida) {
        public Movimiento {
            avisos = List.copyOf(avisos);
        }

        /** Lo que no decide una medida de cuenta: casi todo. */
        public Movimiento(UUID eventoId, UUID agregadoId, Instant ocurridoEn, List<Aviso> avisos) {
            this(eventoId, agregadoId, ocurridoEn, avisos, false);
        }
    }

    /** Un aviso para una persona: el tipo del catalogo y las variables de sus plantillas. */
    public record Aviso(String tipo, UUID usuarioId, Map<String, String> variables, String clave) {
        public Aviso {
            variables = Map.copyOf(variables);
        }

        /** Casi siempre el hecho se identifica con su tipo. */
        public Aviso(String tipo, UUID usuarioId, Map<String, String> variables) {
            this(tipo, usuarioId, variables, tipo);
        }
    }
}
