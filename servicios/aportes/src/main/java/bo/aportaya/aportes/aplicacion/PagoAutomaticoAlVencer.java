package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.CorridaPagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio.Candidata;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio.Cursor;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El pago automatico de la cuota: opcional, lo enciende la persona, y se intenta el dia que vence y cada dia siguiente
 * mientras dure la gracia. Cobra la cuota completa o nada.
 *
 * <p>Pide el debito a nombre de la PERSONA, como si lo hubiera tocado ella: {@code nucleo-financiero} decide si le alcanza, y
 * hasta entonces la cuota no figura pagada. Si no alcanza, el pago queda {@code RECHAZADO}; se avisa el primer fallo y el del
 * ultimo dia ({@link PagoAutomaticoRepositorio#rechazo}).
 *
 * <p>Un intento por cuota y por dia ({@link #claveDe}). Corre varias veces por dia: las siguientes piden solo lo que ese dia no
 * se pudo pedir, por ejemplo porque {@code grupos} no contestaba. Cada cuota va en su transaccion y el fallo de una no frena a las
 * demas.
 */
@Service
public class PagoAutomaticoAlVencer {

    private static final Logger LOG = LoggerFactory.getLogger(PagoAutomaticoAlVencer.class);

    /** La persona la pago a mano despues de que empezo la tanda: ya pagada, o esperando su debito. No es una falla. */
    private static final Set<CodigoError> YA_SE_PAGA = Set.of(CodigoError.de(21, 1), CodigoError.de(21, 18));

    /** Unica por cuota (la base la busca junto con la obligacion): alcanza con el dia. */
    public static String claveDe(LocalDate dia) {
        return PagoAutomaticoRepositorio.CLAVE + dia;
    }

    /**
     * Con {@code grupos} contestando siempre en el limite de su espera, un lote entra en los 10 minutos del candado, que se renueva
     * antes de cada uno.
     */
    static final int LOTE = 50;

    private static final int PEDIDA = 0;
    private static final int NO_CORRESPONDE = 1;
    private static final int SIN_DATOS = 2;
    private static final int FALLIDA = 3;

    /** Que paso con cada cuota candidata: {@code pedidas} espera el debito, no es «cobradas». */
    public record Resultado(int pedidas, int noCorresponde, int sinDatos, int fallidas) {}

    private final Datos datos;
    private final PagoAutomaticoRepositorio repositorio;
    private final CorridaPagoAutomaticoRepositorio corridas;
    private final CU21PagarConSaldo pagarConSaldo;
    private final DatosAjenosDelPagoAutomatico ajenos;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public PagoAutomaticoAlVencer(
            Datos datos,
            PagoAutomaticoRepositorio repositorio,
            CorridaPagoAutomaticoRepositorio corridas,
            CU21PagarConSaldo pagarConSaldo,
            DatosAjenosDelPagoAutomatico ajenos,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.corridas = corridas;
        this.pagarConSaldo = pagarConSaldo;
        this.ajenos = ajenos;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    /**
     * De a {@link #LOTE} cuotas. Cada corrida deja su constancia, tambien la que se corta: es lo que mira ALR-62.
     *
     * @param antesDeCadaLote para renovar el candado; si falla, la corrida se corta ahi
     */
    public Resultado correr(ContextoSesion sistema, Runnable antesDeCadaLote) {
        var hoy = reloj.hoy();
        var cuenta = new int[4];
        // En su propia transaccion, antes de trabajar: ALR-62 no la da por faltante mientras corre.
        var inicio = transaccion.execute(t -> datos.conContexto(sistema, dsl -> corridas.empezar(dsl, hoy, ahora())));
        try {
            var desde = Cursor.INICIO;
            List<Candidata> lote;
            do {
                antesDeCadaLote.run();
                var cursor = desde;
                lote = transaccion.execute(
                        t -> datos.conContexto(sistema, dsl -> repositorio.vencidas(dsl, hoy, cursor, LOTE)));
                for (Candidata c : lote) {
                    cuenta[intentar(c, hoy, sistema)]++;
                    desde = c.lugar();
                }
            } while (lote.size() == LOTE);
        } catch (RuntimeException seCorto) {
            try {
                cerrar(sistema, inicio, hoy, false, cuenta);
            } catch (RuntimeException tampoco) {
                // Sin base no hay cierre: ALR-62 lo ve igual, porque empezo y no cerro.
                seCorto.addSuppressed(tampoco);
            }
            throw seCorto;
        }
        return cerrar(sistema, inicio, hoy, true, cuenta);
    }

    private Resultado cerrar(ContextoSesion sistema, UUID inicio, LocalDate hoy, boolean terminada, int[] cuenta) {
        var r = new Resultado(cuenta[PEDIDA], cuenta[NO_CORRESPONDE], cuenta[SIN_DATOS], cuenta[FALLIDA]);
        transaccion.executeWithoutResult(t -> datos.conContexto(sistema, dsl -> {
            corridas.cerrar(
                    dsl, inicio, hoy, ahora(), terminada, r.pedidas(), r.noCorresponde(), r.sinDatos(), r.fallidas());
            return null;
        }));
        return r;
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private int intentar(Candidata c, LocalDate hoy, ContextoSesion sistema) {
        try {
            // Se pregunta FUERA de la transaccion del cobro (invariante 6).
            var titular = ajenos.titular(c.participanteId(), c.periodoId());
            if (titular.isEmpty()) {
                return SIN_DATOS;
            }
            // El periodo cerro, ya no participa, o la participacion cambio de manos: la persona de hoy no confirmo
            // nada.
            if (!titular.get().periodoAbierto() || !titular.get().usuarioId().equals(c.encendidoPor())) {
                return NO_CORRESPONDE;
            }
            return pedir(c, titular.get(), hoy, sistema) ? PEDIDA : NO_CORRESPONDE;
        } catch (RuntimeException e) {
            if (e instanceof ErrorDeNegocio negocio && YA_SE_PAGA.contains(negocio.codigo())) {
                return NO_CORRESPONDE;
            }
            // Solo la clase: nunca montos ni personas (regla 90.2.1).
            LOG.warn(
                    "pago automatico: una cuota no se pudo pedir ({})",
                    e.getClass().getSimpleName());
            return FALLIDA;
        }
    }

    /**
     * El importe es el que se leyo al elegirla: si cambio en el medio, se rechaza y la corrida siguiente lo vuelve a mirar.
     *
     * @return falso si otra replica ya la habia pedido hoy, o si la persona lo apago o termino de pagar a mano despues de que empezo la tanda. Se mira en la misma
     *     transaccion del cobro y con la preferencia tomada: apagarlo espera a que este cobro termine, y despues de apagado no se pide nada mas.
     */
    private boolean pedir(
            Candidata c, DatosAjenosDelPagoAutomatico.Titular titular, LocalDate hoy, ContextoSesion sistema) {
        var persona = ContextoSesion.de(
                titular.usuarioId(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        return Boolean.TRUE.equals(transaccion.execute(t -> {
            boolean sigue = datos.conContexto(
                    sistema,
                    dsl -> repositorio.tomarSiSigueEncendidaPor(dsl, c.participanteId(), titular.usuarioId())
                            && repositorio.siguePendiente(dsl, c.obligacionId()));
            return sigue
                    && pagarConSaldo
                            .pagarConSaldo(
                                    claveDe(hoy),
                                    c.obligacionId(),
                                    Optional.of(c.pendiente()),
                                    true,
                                    titular.rotulo(),
                                    persona)
                            .esNuevo();
        }));
    }
}
