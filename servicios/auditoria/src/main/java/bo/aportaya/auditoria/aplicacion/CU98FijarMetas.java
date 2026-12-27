package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.Meta;
import bo.aportaya.auditoria.dominio.Pagina;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.MetaRepositorio;
import bo.aportaya.auditoria.infraestructura.TableroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-98 · las metas (D1): el dueño del area la propone y otra persona la aprueba, antes de que el periodo empiece. Una
 * meta aprobada no cambia: el semaforo de un periodo no se reescribe despues de visto.
 */
@Service
public class CU98FijarMetas {

    static final CodigoError PERIODO_EMPEZADO = CodigoError.de(98, 8);
    static final CodigoError INEXISTENTE = CodigoError.de(98, 10);
    static final CodigoError LA_PROPUSO = CodigoError.de(98, 11);
    static final CodigoError YA_APROBADA = CodigoError.de(98, 12);
    static final CodigoError CAMBIO = CodigoError.de(98, 13);

    private final Datos datos;
    private final MetaRepositorio metas;
    private final TableroRepositorio tableros;
    private final BitacoraRepositorio bitacora;
    private final Reloj reloj;

    public CU98FijarMetas(
            Datos datos,
            MetaRepositorio metas,
            TableroRepositorio tableros,
            BitacoraRepositorio bitacora,
            Reloj reloj) {
        this.datos = datos;
        this.metas = metas;
        this.tableros = tableros;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    public record Propuesta(String codigo, String unidad, String periodo, BigDecimal valor) {}

    /** Proponer otra vez cambia la propuesta pendiente; repetir la misma no cambia nada. */
    @Transactional
    public Meta proponer(Propuesta p, ContextoSesion ctx, Set<String> duenos) {
        return datos.conContexto(ctx, dsl -> {
            OffsetDateTime ahora = ahora();
            IndicadorALaVista.exigir(dsl, tableros, duenos, p.codigo(), ahora);
            exigirSinEmpezar(p.periodo(), ahora);
            metas.deAUno(dsl, p.codigo(), p.unidad(), p.periodo());
            var previa = metas.de(dsl, p.codigo(), p.unidad(), p.periodo());
            if (previa.isEmpty()) {
                UUID id = metas.crear(dsl, p.codigo(), p.unidad(), p.periodo(), p.valor(), ctx.usuarioId(), ahora);
                rastro(dsl, id, ctx, "{}", json(p.valor(), "PROPUESTA"), ahora);
                return leer(dsl, id);
            }
            Meta antes = previa.get();
            if (antes.aprobada()) {
                throw new ConflictoDeEstado(YA_APROBADA, "Esa meta ya esta aprobada y no cambia.");
            }
            if (antes.valor().compareTo(p.valor()) == 0 && antes.propuestaPor().equals(ctx.usuarioId())) {
                return antes;
            }
            metas.reproponer(dsl, antes.id(), p.valor(), ctx.usuarioId(), ahora);
            rastro(dsl, antes.id(), ctx, json(antes.valor(), "PROPUESTA"), json(p.valor(), "PROPUESTA"), ahora);
            return leer(dsl, antes.id());
        });
    }

    /** Se aprueba la version que se leyo. Volver a aprobar lo que uno mismo aprobo devuelve lo mismo. */
    @Transactional
    public Meta aprobar(UUID id, int version, ContextoSesion ctx, Set<String> duenos) {
        return datos.conContexto(ctx, dsl -> {
            OffsetDateTime ahora = ahora();
            Meta meta = metas.porId(dsl, id)
                    .filter(m -> IndicadorALaVista.todos(dsl, tableros, duenos, ahora)
                            .contains(m.codigo()))
                    .orElseThrow(() -> new ErrorConEstado(404, INEXISTENTE, "No existe esa meta."));
            if (meta.propuestaPor().equals(ctx.usuarioId())) {
                throw new ErrorConEstado(
                        403, LA_PROPUSO, "La meta la aprueba una persona distinta de quien la propuso.");
            }
            // Repetir su propia aprobacion devuelve lo mismo.
            if (ctx.usuarioId().equals(meta.aprobadaPor())) {
                return meta;
            }
            if (meta.aprobada()) {
                throw new ConflictoDeEstado(YA_APROBADA, "Esa meta ya esta aprobada y no cambia.");
            }
            exigirSinEmpezar(meta.periodo(), ahora);
            if (!metas.aprobar(dsl, id, version, ctx.usuarioId(), ahora)) {
                throw new ConflictoDeEstado(CAMBIO, "La propuesta cambio despues de que la abriste. Volve a mirarla.");
            }
            rastro(dsl, id, ctx, json(meta.valor(), "PROPUESTA"), json(meta.valor(), "APROBADA"), ahora);
            return leer(dsl, id);
        });
    }

    @Transactional(readOnly = true)
    public Pagina<Meta> listar(ContextoSesion ctx, Set<String> duenos, int pagina, int limite) {
        return datos.conContexto(
                ctx, dsl -> metas.listar(dsl, IndicadorALaVista.todos(dsl, tableros, duenos, ahora()), pagina, limite));
    }

    private static void exigirSinEmpezar(String periodo, OffsetDateTime ahora) {
        if (!RegistroDeIndicadores.inicio(periodo).isAfter(ahora)) {
            throw new ErrorDeNegocio(PERIODO_EMPEZADO, "La meta se fija antes de que empiece el periodo.");
        }
    }

    private Meta leer(DSLContext dsl, UUID id) {
        return metas.porId(dsl, id).orElseThrow();
    }

    private void rastro(
            DSLContext dsl, UUID id, ContextoSesion ctx, String antes, String despues, OffsetDateTime ahora) {
        bitacora.registrarCambioDeConfiguracion(
                dsl,
                "meta_de_indicador",
                id,
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                antes,
                despues,
                ahora);
    }

    /** Un numero y un estado fijo: no hay nada que escapar. */
    private static String json(BigDecimal valor, String estado) {
        return "{\"valor\":\"" + valor.toPlainString() + "\",\"estado\":\"" + estado + "\"}";
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }
}
