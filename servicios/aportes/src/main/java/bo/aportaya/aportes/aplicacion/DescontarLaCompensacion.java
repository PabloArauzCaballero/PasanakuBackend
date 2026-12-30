package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.SaldoDeLaObligacion;
import bo.aportaya.aportes.infraestructura.CoberturaEnLaCuotaRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-056 A5 · al cerrar el fondo, lo que se compenso con la devolucion del moroso deja de deberse tambien aca: sin esto la
 * persona pagaria con su aporte al fondo y otra vez con su billetera.
 */
@Service
public class DescontarLaCompensacion {

    public static final String CONSUMIDOR = "aportes.deuda-compensada";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000c0c0");

    public record Compensada(UUID eventoId, UUID correlationId, UUID cuotaId, Dinero monto) {}

    private final Datos datos;
    private final ObligacionRepositorio obligaciones;
    private final CoberturaEnLaCuotaRepositorio coberturas;
    private final Consumidos consumidos;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public DescontarLaCompensacion(
            Datos datos,
            ObligacionRepositorio obligaciones,
            CoberturaEnLaCuotaRepositorio coberturas,
            Consumidos consumidos) {
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.coberturas = coberturas;
        this.consumidos = consumidos;
    }

    /** {@code false}: repetido, o no queda nada por descontar. */
    @Transactional
    public boolean descontar(Compensada c) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(c.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            // Sin la reposicion todavia (la cobertura no llego) no se marca: se reintenta.
            UUID id = coberturas
                    .reposicionDe(dsl, c.cuotaId())
                    .orElseThrow(() ->
                            new IllegalStateException("La cuota " + c.cuotaId() + " todavia no tiene su reposicion."));
            var reposicion = obligaciones.bloquear(dsl, id).orElseThrow();
            if (!consumidos.registrar(dsl, c.eventoId(), CONSUMIDOR)) {
                return false;
            }
            if (enProceso.hayEn(dsl, id)) {
                throw new AplicarLaCoberturaDelFondo.PagoEnCamino(id);
            }
            Dinero pendiente = reposicion.saldo().pendiente();
            if (pendiente.monto().signum() <= 0) {
                return false;
            }
            Dinero descuento = c.monto().esMayorQue(pendiente) ? pendiente : c.monto();
            var despues = new SaldoDeLaObligacion.Estado(
                    reposicion.saldo().esperado(),
                    reposicion.saldo().pagado(),
                    reposicion.saldo().condonado(),
                    reposicion.saldo().cubiertoPorGarantia().mas(descuento));
            String estado = despues.pendiente().esCero() ? "CUBIERTO_POR_GARANTIA" : reposicion.estado();
            if (!coberturas.cubrir(dsl, id, descuento, estado, reposicion.version())) {
                throw new IllegalStateException("La cuota " + id + " cambio bajo candado.");
            }
            return true;
        });
    }
}
