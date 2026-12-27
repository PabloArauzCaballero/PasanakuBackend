package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio.Candidata;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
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
 * <p>Un intento por cuota y por dia ({@link #claveDe}): otra replica u otra corrida devuelven el mismo pago. Cada cuota va en
 * su transaccion y el fallo de una no frena a las demas.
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

    /** Que paso con cada cuota candidata: {@code pedidas} espera el debito, no es «cobradas». */
    public record Resultado(int pedidas, int noCorresponde, int sinDatos, int fallidas) {}

    private final Datos datos;
    private final PagoAutomaticoRepositorio repositorio;
    private final CU21PagarConSaldo pagarConSaldo;
    private final DatosAjenosDelPagoAutomatico ajenos;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public PagoAutomaticoAlVencer(
            Datos datos,
            PagoAutomaticoRepositorio repositorio,
            CU21PagarConSaldo pagarConSaldo,
            DatosAjenosDelPagoAutomatico ajenos,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.repositorio = repositorio;
        this.pagarConSaldo = pagarConSaldo;
        this.ajenos = ajenos;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    public Resultado correr(ContextoSesion sistema) {
        var hoy = reloj.hoy();
        var candidatas = transaccion.execute(t -> datos.conContexto(sistema, dsl -> repositorio.vencidas(dsl, hoy)));
        int pedidas = 0;
        int noCorresponde = 0;
        int sinDatos = 0;
        int fallidas = 0;
        for (Candidata c : candidatas) {
            try {
                // Se pregunta FUERA de la transaccion del cobro (invariante 6).
                var titular = ajenos.titular(c.participanteId(), c.periodoId());
                if (titular.isEmpty()) {
                    sinDatos++;
                } else if (!titular.get().periodoAbierto()
                        || !titular.get().usuarioId().equals(c.encendidoPor())) {
                    // El periodo cerro, o la participacion cambio de manos: la persona de hoy no confirmo nada.
                    noCorresponde++;
                } else if (pedir(c, titular.get(), hoy, sistema)) {
                    pedidas++;
                } else {
                    noCorresponde++;
                }
            } catch (RuntimeException e) {
                if (e instanceof ErrorDeNegocio negocio && YA_SE_PAGA.contains(negocio.codigo())) {
                    noCorresponde++;
                    continue;
                }
                fallidas++;
                // Solo la clase: nunca montos ni personas (regla 90.2.1).
                LOG.warn(
                        "pago automatico: una cuota no se pudo pedir ({})",
                        e.getClass().getSimpleName());
            }
        }
        return new Resultado(pedidas, noCorresponde, sinDatos, fallidas);
    }

    /**
     * El importe es el que se leyo al elegirla: si cambio en el medio, se rechaza y manana se vuelve a mirar.
     *
     * @return falso si la persona lo apago, o termino de pagar a mano, despues de que empezo la tanda. Se mira en la misma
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
            if (sigue) {
                pagarConSaldo.pagarConSaldo(
                        claveDe(hoy), c.obligacionId(), Optional.of(c.pendiente()), true, titular.rotulo(), persona);
            }
            return sigue;
        }));
    }
}
