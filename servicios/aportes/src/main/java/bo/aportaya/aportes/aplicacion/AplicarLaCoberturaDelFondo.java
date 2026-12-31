package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.SaldoDeLaObligacion;
import bo.aportaya.aportes.infraestructura.CoberturaEnLaCuotaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-056 · {@code garantia.cobertura_aplicada}: el fondo del grupo pago la cuota impaga. La cuota queda cubierta (quien
 * la debia ya no puede pagarla otra vez) y nace lo que ahora le debe al fondo, {@code REPOSICION_COBERTURA}.
 *
 * <ul>
 *   <li><b>Una sola vez</b>: marca de evento y cambio en la misma transaccion, y una cuota ya cubierta no se cubre otra
 *       vez aunque el aviso se republique con otro identificador.
 *   <li><b>Mismo candado que un pago</b> (CU-21): primero la cuota. Con un debito en camino se reintenta mas tarde.
 *   <li><b>Si la persona pago antes</b>, lo que la cobertura puso de mas sale en {@code aportes.cobertura_sobrante} para
 *       que vuelva al fondo: su deuda no puede quedar cobrada dos veces.
 * </ul>
 */
@Service
public class AplicarLaCoberturaDelFondo {

    public static final String CONSUMIDOR = "aportes.cobertura-del-fondo";
    public static final String SOBRANTE = "aportes.cobertura_sobrante";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000c0be");

    public record Cobertura(
            UUID eventoId,
            UUID correlationId,
            UUID coberturaId,
            UUID grupoId,
            UUID obligacionId,
            UUID deudaId,
            Dinero monto) {}

    public enum Resultado {
        CUBIERTA,
        CUBIERTA_CON_SOBRANTE,
        TODO_SOBRANTE,
        DUPLICADO
    }

    /** Hay un debito en camino: no se sabe todavia cuanto falta. El aviso se reintenta, no se descarta. */
    public static final class PagoEnCamino extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        PagoEnCamino(UUID obligacionId) {
            super("La cuota " + obligacionId + " tiene un pago esperando el debito: la cobertura se aplica despues.");
        }
    }

    private final Datos datos;
    private final ObligacionRepositorio obligaciones;
    private final CoberturaEnLaCuotaRepositorio coberturas;
    private final Consumidos consumidos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final AvisoDePeriodoRecaudado recaudado;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public AplicarLaCoberturaDelFondo(
            Datos datos,
            ObligacionRepositorio obligaciones,
            CoberturaEnLaCuotaRepositorio coberturas,
            RecaudoRepositorio recaudos,
            Consumidos consumidos,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.coberturas = coberturas;
        this.consumidos = consumidos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.recaudado = new AvisoDePeriodoRecaudado(recaudos, outbox);
    }

    @Transactional
    public Resultado aplicar(Cobertura c) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(c.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            var cuota = obligaciones
                    .bloquear(dsl, c.obligacionId())
                    .orElseThrow(() -> new IllegalStateException("No existe la cuota " + c.obligacionId() + "."));
            if (!consumidos.registrar(dsl, c.eventoId(), CONSUMIDOR)
                    || cuota.saldo().cubiertoPorGarantia().monto().signum() > 0) {
                return Resultado.DUPLICADO;
            }
            if (enProceso.hayEn(dsl, cuota.id())) {
                throw new PagoEnCamino(cuota.id());
            }
            Dinero cero = Dinero.cero(c.monto().moneda());
            // Anulada o condonada ya no se debe: la cobertura entera sobra.
            boolean sinDeuda = "ANULADO".equals(cuota.estado()) || "CONDONADO".equals(cuota.estado());
            Dinero pendiente = sinDeuda || cuota.saldo().pendiente().esNegativo()
                    ? cero
                    : cuota.saldo().pendiente();
            Dinero aplicado = c.monto().esMayorQue(pendiente) ? pendiente : c.monto();
            Dinero sobrante = c.monto().menos(aplicado);
            var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            if (!aplicado.esCero()) {
                boolean estabaCompleto = recaudado.antes(dsl, cuota);
                var despues = new SaldoDeLaObligacion.Estado(
                        cuota.saldo().esperado(),
                        cuota.saldo().pagado(),
                        cuota.saldo().condonado(),
                        cuota.saldo().cubiertoPorGarantia().mas(aplicado));
                String estado = despues.pendiente().esCero() ? "CUBIERTO_POR_GARANTIA" : cuota.estado();
                if (!coberturas.cubrir(dsl, cuota.id(), aplicado, estado, cuota.version())) {
                    throw new IllegalStateException("La cuota " + cuota.id() + " cambio bajo candado.");
                }
                coberturas.crearReposicion(dsl, cuota, aplicado, reloj.hoy());
                recaudado.siSeCompleto(dsl, estabaCompleto, cuota, c.correlationId(), ahora);
            }
            if (sobrante.esCero()) {
                return Resultado.CUBIERTA;
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            SOBRANTE,
                            "cobertura_incumplimiento",
                            c.coberturaId(),
                            Map.of(
                                    "grupoId", c.grupoId().toString(),
                                    "obligacionId", c.obligacionId().toString(),
                                    "participanteId", cuota.participanteId().toString(),
                                    "coberturaId", c.coberturaId().toString(),
                                    "deudaId", c.deudaId().toString(),
                                    "monto", sobrante.monto().toPlainString(),
                                    "moneda", sobrante.moneda().name()),
                            c.correlationId()));
            return aplicado.esCero() ? Resultado.TODO_SOBRANTE : Resultado.CUBIERTA_CON_SOBRANTE;
        });
    }
}
