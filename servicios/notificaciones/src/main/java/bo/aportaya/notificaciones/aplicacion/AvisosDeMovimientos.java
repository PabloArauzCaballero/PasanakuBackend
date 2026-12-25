package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.AvisosPreviosRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
    private static final String SEGURIDAD = "SEGURIDAD";
    private static final String VENTA_NUEVA = "VENTA_NUEVA";
    private static final String ENTREGA_EN_ESPERA = "ENTREGA_EN_ESPERA";
    /** La marca, por periodo, de que el pago ya se pidio. */
    private static final String PAGO_YA_PEDIDO = "notificaciones.pago-de-la-entrega";

    private static final String ENTREGA_DESTRABADA = "ENTREGA_DESTRABADA";
    /** Quien compro siempre recibe uno de estos cuando la compra deja de estar por entregarse. */
    private static final List<String> FINALES_DE_UNA_COMPRA =
            List.of("COMPRA_ENTREGADA", "COMPRA_CANCELADA", "COMPRA_DEVUELTA");

    /** Los canales encendidos por omision, en orden estable. */
    private static final List<Canal> CANALES = Canal.encendidosPorOmision().stream()
            .sorted(Comparator.comparing(Canal::name))
            .toList();

    private final Datos datos;
    private final Consumidos consumidos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;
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
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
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
            if (movimiento.avisos().isEmpty()) {
                // Un evento anterior al pacto no dice de quien es: no se adivina.
                return Resultado.SIN_DESTINATARIO;
            }
            if (superado(dsl, movimiento)) {
                return Resultado.SUPERADO;
            }
            boolean viejo = movimiento.ocurridoEn().isBefore(reloj.ahora().minus(antiguedadMaxima));
            movimiento.avisos().forEach(aviso -> despachar(dsl, movimiento.agregadoId(), aviso, viejo, ctx));
            return viejo ? Resultado.AVISADO_TARDE : Resultado.AVISADO;
        });
    }

    /**
     * «Tenes una venta por entregar» que llega tarde (un reintento) no puede salir si esa compra ya se entrego, se cancelo o
     * vencio: el negocio entregaria algo que nadie le paga. Los demas avisos valen en cualquier orden.
     */
    private boolean superado(DSLContext dsl, Movimiento movimiento) {
        if (movimiento.avisos().stream().allMatch(a -> ENTREGA_DESTRABADA.equals(a.tipo()))) {
            // Son dos temas: queda anotado por si «en espera» todavia viene en camino.
            consumidos.registrar(dsl, movimiento.agregadoId(), PAGO_YA_PEDIDO);
            // A quien nunca se le dijo que esperaba no se le dice que dejo de esperar.
            return !previos.hayAlguno(dsl, movimiento.agregadoId(), List.of(ENTREGA_EN_ESPERA));
        }
        if (movimiento.avisos().stream().allMatch(a -> ENTREGA_EN_ESPERA.equals(a.tipo()))) {
            return previos.anotado(dsl, movimiento.agregadoId(), PAGO_YA_PEDIDO);
        }
        return movimiento.avisos().stream().allMatch(a -> VENTA_NUEVA.equals(a.tipo()))
                && previos.hayAlguno(dsl, movimiento.agregadoId(), FINALES_DE_UNA_COMPRA);
    }

    /** Un aviso por canal permitido; CU-80 deja la bandeja y manda por el primer externo que se pueda. */
    private void despachar(DSLContext dsl, UUID agregado, Aviso aviso, boolean viejo, ContextoSesion ctx) {
        UUID evento = notificaciones
                .eventoPorTipo(dsl, aviso.tipo())
                .orElseThrow(() -> new IllegalStateException(
                        "El catalogo no tiene el evento notificable " + aviso.tipo() + " activo"));
        var politica = notificaciones.evento(dsl, evento).orElseThrow();
        List<String> permitidos = viejo && !SEGURIDAD.equals(politica.categoria())
                ? List.of(Canal.IN_APP.name())
                : politica.canalesPermitidos();
        String hecho = aviso.tipo() + ":" + agregado + ":" + aviso.usuarioId() + ":";
        for (Canal canal : CANALES) {
            if (permitidos.contains(canal.name())) {
                cu80.prepararEn(
                        dsl,
                        new EntradaDespacho(
                                evento,
                                aviso.usuarioId(),
                                canal.name(),
                                aviso.tipo() + "_" + canal.name(),
                                aviso.variables(),
                                false,
                                hecho + canal.name()),
                        ctx);
            }
        }
        cu80.confirmarEn(dsl, hecho, ctx);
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
    public record Movimiento(UUID eventoId, UUID agregadoId, Instant ocurridoEn, List<Aviso> avisos) {
        public Movimiento {
            avisos = List.copyOf(avisos);
        }
    }

    /** Un aviso para una persona: el tipo del catalogo y las variables de sus plantillas. */
    public record Aviso(String tipo, UUID usuarioId, Map<String, String> variables) {
        public Aviso {
            variables = Map.copyOf(variables);
        }
    }
}
