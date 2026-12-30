package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-19 frente al cierre del grupo (R-BIL-51): una cuota se devuelve una sola vez, y quien decide es el libro.
 *
 * <ul>
 *   <li>{@code nucleo_financiero.aporte_cerrado}: la cuota se cierra (vuelve con el reparto, o su devolucion quedo pendiente). Desde ahi no se pide ni se aprueba un
 *       reembolso de ese pago, y los que estaban pedidos quedan {@code RECHAZADO}.
 *   <li>{@code nucleo_financiero.reembolso_rechazado}: se aprobo un reembolso que el libro no hizo. Pasa a {@code RECHAZADO} y
 *       la cuota recupera lo pagado: esa plata nunca salio.
 * </ul>
 */
@Service
public class CU19SeguirElCierre {

    public static final String CONSUMIDOR = "aportes.reembolsos-rechazados";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5eb");

    public static final String CONSUMIDOR_DE_APLICADOS = "aportes.reembolsos-aplicados";

    /** {@code motivo}: por que no admite reembolso. Un aviso sin motivo es el de la cuota que vuelve con el reparto. */
    public record AporteCerrado(UUID correlationId, UUID pagoId, String motivo) {

        public AporteCerrado(UUID correlationId, UUID pagoId) {
            this(correlationId, pagoId, "APORTE_YA_DEVUELTO");
        }
    }

    public record ReembolsoAplicado(UUID eventoId, UUID correlationId, UUID reembolsoId, UUID pagoId) {}

    public record ReembolsoRechazado(UUID eventoId, UUID correlationId, UUID reembolsoId, UUID pagoId, String motivo) {}

    private final Datos datos;
    private final PagoRepositorio pagos;
    private final ObligacionRepositorio obligaciones;
    private final CierreDeReembolsos reembolsos;
    private final Consumidos consumidos;

    public CU19SeguirElCierre(
            Datos datos,
            PagoRepositorio pagos,
            ObligacionRepositorio obligaciones,
            CierreDeAportesRepositorio cierres,
            Consumidos consumidos,
            AuditoriaRepositorio auditoria,
            Reloj reloj) {
        this.datos = datos;
        this.pagos = pagos;
        this.obligaciones = obligaciones;
        this.reembolsos = new CierreDeReembolsos(pagos, obligaciones, cierres, auditoria, reloj);
        this.consumidos = consumidos;
    }

    /** @return cuantos reembolsos pedidos quedaron rechazados; repetido, ninguno. */
    @Transactional
    public int cerrado(AporteCerrado e) {
        return datos.conContexto(sistema(e.correlationId()), dsl -> {
            tomarLaCuota(dsl, e.pagoId());
            if (!consumidos.registrar(dsl, e.pagoId(), CierreDeAportesRepositorio.MARCA_PAGO_CERRADO)) {
                return 0;
            }
            if ("APORTE_EN_RESTITUCION".equals(e.motivo())) {
                consumidos.registrar(dsl, e.pagoId(), CierreDeAportesRepositorio.MARCA_PAGO_EN_RESTITUCION);
            }
            return reembolsos
                    .cerrarPedidos(dsl, e.pagoId(), e.motivo(), e.correlationId())
                    .size();
        });
    }

    /** @return si deshizo el reembolso; repetido, no. */
    @Transactional
    public boolean rechazado(ReembolsoRechazado e) {
        return datos.conContexto(sistema(e.correlationId()), dsl -> {
            var cuota = tomarLaCuota(dsl, e.pagoId());
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return false;
            }
            var reembolso = pagos.verReembolso(dsl, e.reembolsoId())
                    .filter(r -> r.pagoId().equals(e.pagoId()))
                    .orElseThrow(() -> new IllegalStateException(
                            "El reembolso rechazado " + e.reembolsoId() + " no es de ese pago: se reintenta."));
            // Falso si la reversa del mismo pago llego antes y ya lo deshizo.
            return reembolsos.deshacer(dsl, cuota, reembolso, e.motivo(), e.correlationId());
        });
    }

    /**
     * El libro movio la plata: recien ahora el reembolso esta hecho. Repetido, nada.
     *
     * @return si paso a {@code EJECUTADO}
     */
    @Transactional
    public boolean aplicado(ReembolsoAplicado e) {
        return datos.conContexto(sistema(e.correlationId()), dsl -> {
            tomarLaCuota(dsl, e.pagoId());
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR_DE_APLICADOS)) {
                return false;
            }
            var reembolso = pagos.verReembolso(dsl, e.reembolsoId())
                    .filter(r -> r.pagoId().equals(e.pagoId()))
                    .orElseThrow(() -> new IllegalStateException(
                            "El reembolso aplicado " + e.reembolsoId() + " no es de ese pago: se reintenta."));
            return reembolsos.confirmar(dsl, reembolso.id(), e.correlationId());
        });
    }

    private ObligacionRepositorio.Obligacion tomarLaCuota(DSLContext dsl, UUID pagoId) {
        var pago = pagos.ver(dsl, pagoId)
                .orElseThrow(() -> new IllegalStateException("El pago " + pagoId + " no existe: se reintenta."));
        return obligaciones.bloquear(dsl, pago.obligacionId()).orElseThrow();
    }

    private static ContextoSesion sistema(UUID correlacion) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
    }
}
