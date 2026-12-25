package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.SaldoDeLaObligacion;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-19 frente al cierre del grupo (R-BIL-51): una cuota se devuelve una sola vez, y quien decide es el libro.
 *
 * <ul>
 *   <li>{@code nucleo_financiero.aporte_cerrado}: la cuota vuelve con el reparto. Desde ahi no se pide ni se aprueba un
 *       reembolso de ese pago, y los que estaban pedidos quedan {@code RECHAZADO}.
 *   <li>{@code nucleo_financiero.reembolso_rechazado}: se aprobo un reembolso que el libro no hizo. Pasa a {@code RECHAZADO} y
 *       la cuota recupera lo pagado: esa plata nunca salio.
 * </ul>
 */
@Service
public class CU19SeguirElCierre {

    public static final String CONSUMIDOR = "aportes.reembolsos-rechazados";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5eb");

    public record AporteCerrado(UUID correlationId, UUID pagoId) {}

    public record ReembolsoRechazado(UUID eventoId, UUID correlationId, UUID reembolsoId, UUID pagoId, String motivo) {}

    private final Datos datos;
    private final PagoRepositorio pagos;
    private final ObligacionRepositorio obligaciones;
    private final CierreDeAportesRepositorio cierres;
    private final Consumidos consumidos;
    private final AuditoriaRepositorio auditoria;
    private final Reloj reloj;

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
        this.cierres = cierres;
        this.consumidos = consumidos;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    /** @return cuantos reembolsos pedidos quedaron rechazados; repetido, ninguno. */
    @Transactional
    public int cerrado(AporteCerrado e) {
        return datos.conContexto(sistema(e.correlationId()), dsl -> {
            tomarLaCuota(dsl, e.pagoId());
            if (!consumidos.registrar(dsl, e.pagoId(), CierreDeAportesRepositorio.MARCA_PAGO_CERRADO)) {
                return 0;
            }
            int rechazados = 0;
            for (UUID reembolsoId : cierres.solicitados(dsl, e.pagoId())) {
                rechazados += rechazar(dsl, reembolsoId, "SOLICITADO", "APORTE_YA_DEVUELTO", e.correlationId()) ? 1 : 0;
            }
            return rechazados;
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
            if (!rechazar(dsl, reembolso.id(), "EJECUTADO", e.motivo(), e.correlationId())) {
                return false;
            }
            var pagado = cuota.saldo().pagado().mas(reembolso.monto());
            // Si quien pago ya se habia ido, la cuota se achico al devolverle una parte: vuelve a su tamaño.
            cierres.reponerLoEsperado(dsl, cuota.id(), pagado);
            var saldo = new SaldoDeLaObligacion.Estado(
                    pagado.esMayorQue(cuota.saldo().esperado())
                            ? pagado
                            : cuota.saldo().esperado(),
                    pagado,
                    cuota.saldo().condonado(),
                    cuota.saldo().cubiertoPorGarantia());
            if (!obligaciones.acreditar(
                    dsl,
                    cuota.id(),
                    reembolso.monto(),
                    SaldoDeLaObligacion.estadoSinMora(saldo),
                    cuota.version(),
                    ahora())) {
                throw new IllegalStateException("La cuota " + cuota.id() + " cambio bajo el candado: se reintenta.");
            }
            return true;
        });
    }

    private ObligacionRepositorio.Obligacion tomarLaCuota(DSLContext dsl, UUID pagoId) {
        var pago = pagos.ver(dsl, pagoId)
                .orElseThrow(() -> new IllegalStateException("El pago " + pagoId + " no existe: se reintenta."));
        return obligaciones.bloquear(dsl, pago.obligacionId()).orElseThrow();
    }

    private boolean rechazar(DSLContext dsl, UUID reembolsoId, String desde, String motivo, UUID correlacion) {
        if (!cierres.rechazar(dsl, reembolsoId, desde, ahora())) {
            return false;
        }
        auditoria.registrar(
                dsl,
                "reembolso",
                reembolsoId,
                "CAMBIO_ESTADO",
                null,
                "SISTEMA",
                correlacion,
                "{\"estado\":\"%s\"}".formatted(desde),
                "{\"estado\":\"RECHAZADO\"}",
                motivo,
                ahora());
        return true;
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static ContextoSesion sistema(UUID correlacion) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
    }
}
