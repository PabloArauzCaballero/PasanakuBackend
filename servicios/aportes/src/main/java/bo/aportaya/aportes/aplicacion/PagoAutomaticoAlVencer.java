package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio.Candidata;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * H3.S1.M4 (supuesto recomendado, a confirmar con Pablo) · el pago automatico es opcional por participante, se dispara AL
 * VENCER la fecha limite de pago (no antes) y cobra la cuota COMPLETA solo si el saldo la cubre. Si no alcanza, o si algun
 * dueño no responde, no cobra nada parcial: la cuota sigue por el camino normal (pago manual y mora).
 *
 * <p>No decide el cobro: llama a {@link CU21PagarConSaldo}, con la clave {@link #claveDe}, de modo que un
 * segundo disparo, otra replica o un reintento devuelven el pago original (idempotencia por la clave del cobro). Cada cuota
 * se procesa en su propia transaccion y el fallo de una no frena a las demas. Sin datos de personas en el rastro (90.2.1).
 */
@Service
public class PagoAutomaticoAlVencer {

    private static final Logger LOG = LoggerFactory.getLogger(PagoAutomaticoAlVencer.class);

    /**
     * La clave de idempotencia del cobro automatico de una cuota: {@code auto:} y el id sin guiones (37 caracteres). Mas
     * larga no cabe: la referencia del saldo ({@code SALDO-<obligacion>-<clave>}) tiene tope de 80 en la base.
     */
    public static String claveDe(UUID obligacionId) {
        return "auto:" + obligacionId.toString().replace("-", "");
    }

    /** Que paso con cada cuota candidata de una corrida. */
    public record Resultado(int cobradas, int saldoInsuficiente, int sinDatos, int fallidas) {}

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

    public Resultado correr(ContextoSesion ctx) {
        var hoy = reloj.hoy();
        var candidatas = transaccion.execute(t -> datos.conContexto(ctx, dsl -> repositorio.vencidas(dsl, hoy)));
        int cobradas = 0;
        int insuficiente = 0;
        int sinDatos = 0;
        int fallidas = 0;
        for (Candidata c : candidatas) {
            try {
                // Los dueños se preguntan FUERA de la transaccion del cobro (invariante 6).
                Optional<Boolean> abierto = ajenos.periodoAbierto(c.periodoId());
                Optional<Dinero> saldo = ajenos.saldoDeBilletera(
                        c.participanteId(), c.pendiente().moneda());
                if (abierto.isEmpty() || saldo.isEmpty()) {
                    sinDatos++;
                    continue;
                }
                if (!abierto.get()) {
                    continue;
                }
                var disponible = saldo.get();
                if (disponible.esMenorQue(c.pendiente())) {
                    insuficiente++;
                    continue;
                }
                // Una transaccion por cuota: el cobro de una no depende de que otra salga bien.
                transaccion.execute(t -> pagarConSaldo.pagarConSaldo(
                        claveDe(c.obligacionId()), c.obligacionId(), Optional.empty(), true, ctx));
                cobradas++;
            } catch (RuntimeException e) {
                fallidas++;
                // Solo la clase: nunca montos ni personas (regla 90.2.1). La cuota se reintenta en la corrida
                // siguiente.
                LOG.warn(
                        "pago automatico: una cuota no se cobro ({})",
                        e.getClass().getSimpleName(),
                        e);
            }
        }
        return new Resultado(cobradas, insuficiente, sinDatos, fallidas);
    }
}
