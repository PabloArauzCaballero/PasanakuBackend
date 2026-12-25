package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.MotivoSinAplicar;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.PagoSinAplicarRepositorio;
import bo.aportaya.aportes.infraestructura.PagoSinAplicarRepositorio.PagoSinAplicar;
import bo.aportaya.aportes.infraestructura.ResolucionDePagoRepositorio;
import bo.aportaya.aportes.infraestructura.ResolucionDePagoRepositorio.Resolucion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-173 · un pago que la pasarela confirmo y no se pudo acreditar: Tesoreria lo ve y lo resuelve entre dos personas, cada una
 * desde su sesion (R-SEG-04). La base lo exige otra vez ({@code ck_resolucion_pago_sin_aplicar_cuatro_ojos}).
 *
 * <p><b>Que se puede hacer hoy</b>: acreditarlo a la cuota de su orden, o anularlo si el extracto del banco muestra que esa plata
 * no entro (el aviso venia repetido). A donde vuelve la que si entro y no corresponde a la cuota es una decision pendiente del
 * dueño del producto: no hay accion para eso y el pago sigue a la vista.
 */
@Service
public class CU173ResolverPagoSinAplicar {

    public enum Accion {
        APLICAR_A_LA_CUOTA,
        ANULAR
    }

    public record EnBandeja(PagoSinAplicar pago, Optional<Resolucion> propuesta) {}

    private final Datos datos;
    private final PagoSinAplicarRepositorio pagos;
    private final ResolucionDePagoRepositorio resoluciones;
    private final PagosSinAplicar sinAplicar;
    private final AuditoriaRepositorio auditoria;
    private final Reloj reloj;

    public CU173ResolverPagoSinAplicar(
            Datos datos,
            PagoSinAplicarRepositorio pagos,
            ResolucionDePagoRepositorio resoluciones,
            PagosSinAplicar sinAplicar,
            AuditoriaRepositorio auditoria,
            Reloj reloj) {
        this.datos = datos;
        this.pagos = pagos;
        this.resoluciones = resoluciones;
        this.sinAplicar = sinAplicar;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<EnBandeja> listar(String estado, Optional<UUID> despuesDe, int limite, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var pagina = pagos.listar(dsl, estado, despuesDe, limite);
            Map<UUID, Resolucion> vivas =
                    resoluciones
                            .vivas(dsl, pagina.stream().map(PagoSinAplicar::id).toList())
                            .stream()
                            .collect(Collectors.toMap(Resolucion::pagoSinAplicarId, Function.identity()));
            return pagina.stream()
                    .map(p -> new EnBandeja(p, Optional.ofNullable(vivas.get(p.id()))))
                    .toList();
        });
    }

    /** Primer acto. Repetirlo con la misma clave devuelve la misma propuesta. */
    @Transactional
    public Resolucion proponer(UUID pagoId, Accion accion, String motivo, UUID clave, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var previa = resoluciones.porClave(dsl, clave);
            if (previa.isPresent()) {
                return laMisma(previa.get(), pagoId, accion, ctx);
            }
            var pago = pendiente(dsl, pagoId);
            if (accion == Accion.APLICAR_A_LA_CUOTA
                    && (pago.ordenId().isEmpty()
                            || pago.usuarioId().isEmpty()
                            || pago.monto().isEmpty())) {
                throw noSePuede(pago.motivo());
            }
            resoluciones
                    .proponer(dsl, pagoId, accion.name(), motivo, ctx.usuarioId(), clave, ahora())
                    .orElseThrow(() ->
                            new ErrorDeNegocio(CodigoError.de(173, 2), "Ese pago ya tiene una propuesta sin revisar."));
            var nueva = resoluciones.porClave(dsl, clave).orElseThrow();
            anotar(dsl, "PROPUESTA", nueva, ctx);
            return nueva;
        });
    }

    /** Quien la propuso, para que la capa web lo compare con quien revisa (CuatroOjos). */
    @Transactional(readOnly = true)
    public UUID propuestaPor(UUID resolucionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> resoluciones
                .ver(dsl, resolucionId)
                .map(Resolucion::propuestaPor)
                .orElseThrow(CU173ResolverPagoSinAplicar::noExiste));
    }

    /** Segundo acto: otra persona aprueba y se ejecuta en la misma transaccion, o no se ejecuta nada. */
    @Transactional
    public void aprobar(UUID resolucionId, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            // El pago primero, siempre: es el orden en que los toman la propuesta y el trabajo que aplica solo.
            var vista = resoluciones.ver(dsl, resolucionId).orElseThrow(CU173ResolverPagoSinAplicar::noExiste);
            var pago = pendiente(dsl, vista.pagoSinAplicarId());
            var propuesta = porRevisar(dsl, resolucionId, ctx);
            OffsetDateTime ahora = ahora();
            UUID traza = UUID.fromString(ctx.traza().id());
            if (Accion.valueOf(propuesta.accion()) == Accion.ANULAR) {
                sinAplicar.anular(dsl, pago, ahora, traza);
            } else {
                sinAplicar.aplicar(dsl, pago, true, ahora, traza).ifPresent(motivo -> {
                    throw noSePuede(motivo);
                });
            }
            revisar(dsl, propuesta, ResolucionDePagoRepositorio.APROBADA, null, ahora, ctx);
            return null;
        });
    }

    @Transactional
    public void rechazar(UUID resolucionId, String motivo, ContextoSesion ctx) {
        datos.conContexto(ctx, dsl -> {
            var propuesta = porRevisar(dsl, resolucionId, ctx);
            revisar(dsl, propuesta, ResolucionDePagoRepositorio.RECHAZADA, motivo, ahora(), ctx);
            return null;
        });
    }

    private PagoSinAplicar pendiente(DSLContext dsl, UUID id) {
        var pago = pagos.bloquear(dsl, id)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(173, 1), "Ese pago no existe."));
        if (!PagoSinAplicarRepositorio.PENDIENTE.equals(pago.estado())) {
            throw new ErrorDeNegocio(CodigoError.de(173, 2), "Ese pago ya esta resuelto.");
        }
        return pago;
    }

    private Resolucion porRevisar(DSLContext dsl, UUID id, ContextoSesion ctx) {
        var propuesta = resoluciones.bloquear(dsl, id).orElseThrow(CU173ResolverPagoSinAplicar::noExiste);
        if (propuesta.propuestaPor().equals(ctx.usuarioId()) || ctx.esSistema()) {
            throw new ErrorDeNegocio(CodigoError.de(173, 3), "Quien revisa no puede ser quien lo propuso.");
        }
        if (!ResolucionDePagoRepositorio.PENDIENTE.equals(propuesta.estado())) {
            throw new ErrorDeNegocio(CodigoError.de(173, 2), "Esa propuesta ya fue revisada.");
        }
        return propuesta;
    }

    private void revisar(
            DSLContext dsl, Resolucion p, String estado, String motivo, OffsetDateTime ahora, ContextoSesion ctx) {
        if (!resoluciones.revisar(dsl, p.id(), estado, ctx.usuarioId(), motivo, ahora)) {
            throw new ErrorDeNegocio(CodigoError.de(173, 2), "Esa propuesta ya fue revisada.");
        }
        anotar(dsl, estado, p, ctx);
    }

    private void anotar(DSLContext dsl, String que, Resolucion p, ContextoSesion ctx) {
        auditoria.registrar(
                dsl,
                "pago_sin_aplicar",
                p.pagoSinAplicarId(),
                "CAMBIO_ESTADO",
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                null,
                "{\"resolucion\":\"%s\",\"accion\":\"%s\",\"estado\":\"%s\"}".formatted(p.id(), p.accion(), que),
                p.motivo(),
                ahora());
    }

    private static Resolucion laMisma(Resolucion previa, UUID pagoId, Accion accion, ContextoSesion ctx) {
        if (!previa.pagoSinAplicarId().equals(pagoId)
                || !previa.accion().equals(accion.name())
                || !previa.propuestaPor().equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(CodigoError.de(173, 2), "La clave de idempotencia ya identifica otra propuesta.");
        }
        return previa;
    }

    private static ErrorDeNegocio noSePuede(MotivoSinAplicar motivo) {
        return new ErrorDeNegocio(
                CodigoError.de(173, 4),
                "Ese pago no se puede acreditar a su cuota: " + motivo.texto() + ".",
                Map.of("motivo", motivo.name()));
    }

    private static ErrorDeNegocio noExiste() {
        return new ErrorDeNegocio(CodigoError.de(173, 1), "Esa propuesta no existe.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
