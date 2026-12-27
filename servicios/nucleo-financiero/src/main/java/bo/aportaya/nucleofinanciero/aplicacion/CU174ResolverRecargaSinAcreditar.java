package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.RecargaSinAcreditar;
import bo.aportaya.nucleofinanciero.dominio.ResolucionDeRecarga;
import bo.aportaya.nucleofinanciero.infraestructura.BitacoraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RecargaSinAcreditarRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ResolucionDeRecargaRepositorio;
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
 * CU-174 · una recarga que el banco cobro y no se pudo sumar al saldo: Tesoreria la ve y la resuelve entre dos personas, cada una
 * desde su sesion (R-SEG-04). La base lo exige otra vez ({@code ck_resolucion_recarga_cuatro_ojos}).
 *
 * <p>Acreditarla, o anularla si el extracto del banco muestra que esa plata no entro. A donde vuelve la que si entro y no se puede
 * acreditar es una decision pendiente del dueño del producto: no hay accion para eso y sigue a la vista.
 */
@Service
public class CU174ResolverRecargaSinAcreditar {

    public enum Accion {
        ACREDITAR,
        ANULAR
    }

    public record EnBandeja(RecargaSinAcreditar recarga, Optional<ResolucionDeRecarga> propuesta) {}

    private final Datos datos;
    private final RecargaSinAcreditarRepositorio recargas;
    private final ResolucionDeRecargaRepositorio resoluciones;
    private final AcreditarLoCobrado acreditacion;
    private final BitacoraRepositorio bitacora;
    private final Reloj reloj;

    public CU174ResolverRecargaSinAcreditar(
            Datos datos,
            RecargaSinAcreditarRepositorio recargas,
            ResolucionDeRecargaRepositorio resoluciones,
            AcreditarLoCobrado acreditacion,
            BitacoraRepositorio bitacora,
            Reloj reloj) {
        this.datos = datos;
        this.recargas = recargas;
        this.resoluciones = resoluciones;
        this.acreditacion = acreditacion;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public List<EnBandeja> listar(String estado, Optional<UUID> despuesDe, int limite, ContextoSesion ctx) {
        return comoSistema(ctx, dsl -> {
            var pagina = recargas.listar(dsl, estado, despuesDe, limite);
            Map<UUID, ResolucionDeRecarga> vivas =
                    resoluciones
                            .vivas(
                                    dsl,
                                    pagina.stream().map(RecargaSinAcreditar::id).toList())
                            .stream()
                            .collect(Collectors.toMap(ResolucionDeRecarga::recargaSinAcreditarId, Function.identity()));
            return pagina.stream()
                    .map(r -> new EnBandeja(r, Optional.ofNullable(vivas.get(r.id()))))
                    .toList();
        });
    }

    /** Primer acto. Repetirlo con la misma clave devuelve la misma propuesta. */
    @Transactional
    public ResolucionDeRecarga proponer(UUID recargaId, Accion accion, String motivo, UUID clave, ContextoSesion ctx) {
        return comoSistema(ctx, dsl -> {
            var previa = resoluciones.porClave(dsl, clave);
            if (previa.isPresent()) {
                return laMisma(previa.get(), recargaId, accion, ctx);
            }
            pendiente(dsl, recargaId);
            resoluciones
                    .proponer(dsl, recargaId, accion.name(), motivo, ctx.usuarioId(), clave, ahora())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(174, 2), "Esa recarga ya tiene una propuesta sin revisar."));
            var nueva = resoluciones.porClave(dsl, clave).orElseThrow();
            anotar(dsl, "PROPUESTA", nueva, ctx);
            return nueva;
        });
    }

    /** Quien la propuso, para que la capa web lo compare con quien revisa (CuatroOjos). */
    @Transactional(readOnly = true)
    public UUID propuestaPor(UUID resolucionId, ContextoSesion ctx) {
        return comoSistema(ctx, dsl -> resoluciones
                .ver(dsl, resolucionId)
                .map(ResolucionDeRecarga::propuestaPor)
                .orElseThrow(CU174ResolverRecargaSinAcreditar::noExiste));
    }

    /** Segundo acto: otra persona aprueba y se ejecuta en la misma transaccion, o no se ejecuta nada. */
    @Transactional
    public void aprobar(UUID resolucionId, ContextoSesion ctx) {
        comoSistema(ctx, dsl -> {
            // La recarga primero, siempre: es el orden en que la toma la propuesta.
            var vista = resoluciones.ver(dsl, resolucionId).orElseThrow(CU174ResolverRecargaSinAcreditar::noExiste);
            var recarga = pendiente(dsl, vista.recargaSinAcreditarId());
            var propuesta = porRevisar(dsl, resolucionId, ctx);
            boolean anular = Accion.valueOf(propuesta.accion()) == Accion.ANULAR;
            UUID transaccionId = anular ? acreditacion.anular(recarga, ctx) : acreditacion.acreditar(recarga, ctx);
            String estado = anular ? RecargaSinAcreditarRepositorio.ANULADA : RecargaSinAcreditarRepositorio.ACREDITADA;
            if (!recargas.cerrar(dsl, recarga.id(), estado, transaccionId, ahora())) {
                throw new IllegalStateException("CU-174 · la recarga " + recarga.id() + " cambio bajo el candado");
            }
            revisar(dsl, propuesta, ResolucionDeRecargaRepositorio.APROBADA, null, ctx);
            return null;
        });
    }

    @Transactional
    public void rechazar(UUID resolucionId, String motivo, ContextoSesion ctx) {
        comoSistema(ctx, dsl -> {
            revisar(dsl, porRevisar(dsl, resolucionId, ctx), ResolucionDeRecargaRepositorio.RECHAZADA, motivo, ctx);
            return null;
        });
    }

    /** El permiso ya se exigio; la politica de fila solo le deja ver estas tablas al sistema. El actor sigue constando. */
    private <T> T comoSistema(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return datos.conContexto(ReglasDeEjecucion.comoOperacion(ctx), trabajo);
    }

    private RecargaSinAcreditar pendiente(DSLContext dsl, UUID id) {
        var recarga = recargas.bloquear(dsl, id)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(174, 1), "Esa recarga no existe."));
        if (!RecargaSinAcreditarRepositorio.PENDIENTE.equals(recarga.estado())) {
            throw new ErrorDeNegocio(CodigoError.de(174, 2), "Esa recarga ya esta resuelta.");
        }
        return recarga;
    }

    private ResolucionDeRecarga porRevisar(DSLContext dsl, UUID id, ContextoSesion ctx) {
        var propuesta = resoluciones.bloquear(dsl, id).orElseThrow(CU174ResolverRecargaSinAcreditar::noExiste);
        if (propuesta.propuestaPor().equals(ctx.usuarioId()) || ctx.esSistema()) {
            throw new ErrorDeNegocio(CodigoError.de(174, 3), "Quien revisa no puede ser quien lo propuso.");
        }
        if (!ResolucionDeRecargaRepositorio.PENDIENTE.equals(propuesta.estado())) {
            throw new ErrorDeNegocio(CodigoError.de(174, 2), "Esa propuesta ya fue revisada.");
        }
        return propuesta;
    }

    private void revisar(DSLContext dsl, ResolucionDeRecarga p, String estado, String motivo, ContextoSesion ctx) {
        if (!resoluciones.revisar(dsl, p.id(), estado, ctx.usuarioId(), motivo, ahora())) {
            throw new ErrorDeNegocio(CodigoError.de(174, 2), "Esa propuesta ya fue revisada.");
        }
        anotar(dsl, estado, p, ctx);
    }

    private void anotar(DSLContext dsl, String que, ResolucionDeRecarga p, ContextoSesion ctx) {
        bitacora.cambioDeEstado(
                dsl,
                "recarga_sin_acreditar",
                p.recargaSinAcreditarId(),
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                "{\"resolucion\":\"%s\",\"accion\":\"%s\",\"estado\":\"%s\"}".formatted(p.id(), p.accion(), que),
                p.motivo(),
                ahora());
    }

    private static ResolucionDeRecarga laMisma(
            ResolucionDeRecarga previa, UUID recargaId, Accion accion, ContextoSesion ctx) {
        if (!previa.recargaSinAcreditarId().equals(recargaId)
                || !previa.accion().equals(accion.name())
                || !previa.propuestaPor().equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(CodigoError.de(174, 2), "La clave de idempotencia ya identifica otra propuesta.");
        }
        return previa;
    }

    private static ErrorDeNegocio noExiste() {
        return new ErrorDeNegocio(CodigoError.de(174, 1), "Esa propuesta no existe.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
