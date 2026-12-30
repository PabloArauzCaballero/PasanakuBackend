package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.SaldoDeLaObligacion;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.CierreDeAportesRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio.Reembolso;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;

/**
 * Cierra los reembolsos que ya no van a mover plata. Un reembolso pedido no devolvio nada: solo cuenta lo que el libro hizo. Todo
 * corre en la transaccion de quien llama, que ya tiene el candado de la cuota.
 */
final class CierreDeReembolsos {

    static final String ATENDIDO_POR_LA_REVERSA = "ATENDIDO_POR_LA_REVERSA";

    private static final String AVISO = "aportes.reembolso_atendido_por_reversa";

    private final PagoRepositorio pagos;
    private final ObligacionRepositorio obligaciones;
    private final CierreDeAportesRepositorio cierres;
    private final AuditoriaRepositorio auditoria;
    private final Reloj reloj;

    CierreDeReembolsos(
            PagoRepositorio pagos,
            ObligacionRepositorio obligaciones,
            CierreDeAportesRepositorio cierres,
            AuditoriaRepositorio auditoria,
            Reloj reloj) {
        this.pagos = pagos;
        this.obligaciones = obligaciones;
        this.cierres = cierres;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    /** Los pedidos sin aprobar de ese pago pasan a {@code RECHAZADO}. */
    List<Reembolso> cerrarPedidos(DSLContext dsl, UUID pagoId, String motivo, UUID correlacion) {
        return cierres.enEstado(dsl, pagoId, "SOLICITADO").stream()
                .filter(id -> rechazar(dsl, id, "SOLICITADO", motivo, correlacion))
                .map(id -> pagos.verReembolso(dsl, id).orElseThrow())
                .toList();
    }

    /** Los aprobados de ese pago que el libro no hizo ni va a hacer: la cuota recupera lo que habian descontado. */
    List<Reembolso> deshacerAprobados(DSLContext dsl, Obligacion cuota, UUID pagoId, String motivo, UUID correlacion) {
        return Stream.concat(
                        cierres.enEstado(dsl, pagoId, "APROBADO").stream(),
                        cierres.enEstado(dsl, pagoId, "EJECUTADO").stream())
                .map(id -> pagos.verReembolso(dsl, id).orElseThrow())
                .filter(r -> deshacer(dsl, obligaciones.ver(dsl, cuota.id()).orElseThrow(), r, motivo, correlacion))
                .toList();
    }

    /** @return {@code false} si ese reembolso ya no estaba aprobado. */
    boolean deshacer(DSLContext dsl, Obligacion cuota, Reembolso reembolso, String motivo, UUID correlacion) {
        if (!rechazar(dsl, reembolso.id(), "APROBADO", motivo, correlacion)
                && !rechazar(dsl, reembolso.id(), "EJECUTADO", motivo, correlacion)) {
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
    }

    /** El libro aviso que movio la plata. {@code false} si ese reembolso ya no estaba en camino. */
    boolean confirmar(DSLContext dsl, UUID reembolsoId, UUID correlacion) {
        if (!cierres.confirmar(dsl, reembolsoId, ahora())) {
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
                "{\"estado\":\"APROBADO\"}",
                "{\"estado\":\"EJECUTADO\"}",
                "Confirmado por el libro",
                ahora());
        return true;
    }

    /**
     * Reversaron el reembolso mismo: esa plata volvio a la cuota. Si ya estaba cerrado no hay nada que hacer: tambien se reverso el
     * pago, y ese aviso llego antes. {@code false} si no hay un reembolso con ese id.
     */
    boolean reversado(DSLContext dsl, UUID reembolsoId, UUID correlacion) {
        var reembolso = pagos.verReembolso(dsl, reembolsoId);
        reembolso.ifPresent(r -> {
            var pago = pagos.ver(dsl, r.pagoId()).orElseThrow();
            var cuota = obligaciones.bloquear(dsl, pago.obligacionId()).orElseThrow();
            deshacer(dsl, cuota, r, "REEMBOLSO_REVERSADO", correlacion);
        });
        return reembolso.isPresent();
    }

    /** Uno por reembolso, para avisarle a quien lo esperaba que la plata volvio por la reversa. */
    void avisar(DSLContext dsl, Outbox outbox, Obligacion cuota, List<Reembolso> cerrados, UUID correlacion) {
        for (var r : cerrados) {
            Map<String, Object> carga = new LinkedHashMap<>();
            carga.put("reembolsoId", r.id().toString());
            carga.put("pagoId", r.pagoId().toString());
            carga.put("obligacionId", cuota.id().toString());
            carga.put("grupoId", cuota.grupoId().toString());
            carga.put("participanteId", cuota.participanteId().toString());
            carga.put("solicitadoPor", r.solicitadoPor().toString());
            carga.put("motivo", ATENDIDO_POR_LA_REVERSA);
            // A quien avisarle. Ausente: no se sabe quien pago, y no se adivina.
            pagos.quienPago(dsl, r.pagoId()).ifPresent(id -> carga.put("usuarioId", id.toString()));
            outbox.emitir(dsl, new EventoDominio(AVISO, "reembolso", r.id(), carga, correlacion));
        }
    }

    private boolean rechazar(DSLContext dsl, UUID reembolsoId, String desde, String motivo, UUID correlacion) {
        if (!cierres.rechazar(dsl, reembolsoId, desde, enPalabras(motivo), ahora())) {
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

    /** Lo que lee quien mira el reembolso. El codigo queda en la bitacora. */
    static String enPalabras(String motivo) {
        return switch (motivo) {
            case ATENDIDO_POR_LA_REVERSA -> "Atendido por el reverso de la cuota";
            case "APORTE_YA_DEVUELTO" -> "Esa plata ya se devolvio por otra via";
            case "APORTE_EN_RESTITUCION" -> "La devolucion de esa cuota esta pendiente: todavia no se pago";
            case "REEMBOLSO_REVERSADO" -> "Se reverso el reembolso";
            case "SALDO_INSUFICIENTE", "DEBITO_NO_APLICADO" -> "El pago no llego a debitarse";
            default -> "Se cerro sin devolver nada";
        };
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
