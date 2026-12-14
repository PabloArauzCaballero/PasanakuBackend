package bo.aportaya.auditoria.aplicacion;

import bo.aportaya.auditoria.dominio.CamposDeElementoCatalogo;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.CatalogosOperativosRepositorio;
import bo.aportaya.auditoria.infraestructura.CatalogosOperativosRepositorio.Fila;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoDetalle;
import bo.aportaya.auditoria.web.generado.modelo.CatalogoOperativoResumen;
import bo.aportaya.auditoria.web.generado.modelo.ElementoCatalogoOperativo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H5.S2 / L12 · Catalogos operativos: listing, element creation, edition, activation and logical deletion.
 *
 * <p>Each write and its {@code comun.bitacora_evento} row go in the same transaction: either both persist or neither.
 * Empty results mean "not found" (404); a rule that does not hold is a {@link ConflictoDeEstado} (409).
 */
@Service
public class GestionarCatalogosOperativos {

    /** The catalog already has an element with that code (also when it was logically deleted). */
    public static final CodigoError CODIGO_REPETIDO = CodigoError.de(130, 11);
    /** Someone else saved the element first: the version sent is not the current one. */
    public static final CodigoError VERSION_VIEJA = CodigoError.de(130, 12);
    /** The element was logically deleted: it cannot be edited, toggled or deleted again. */
    public static final CodigoError DADO_DE_BAJA = CodigoError.de(130, 13);

    private static final String ENTIDAD = "elemento_catalogo_operativo";

    private final CatalogosOperativosRepositorio repositorio;
    private final BitacoraRepositorio bitacora;
    private final Datos datos;
    private final Reloj reloj;
    private final ObjectMapper mapper;

    public GestionarCatalogosOperativos(
            CatalogosOperativosRepositorio repositorio,
            BitacoraRepositorio bitacora,
            Datos datos,
            Reloj reloj,
            ObjectMapper mapper) {
        this.repositorio = repositorio;
        this.bitacora = bitacora;
        this.datos = datos;
        this.reloj = reloj;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<CatalogoOperativoResumen> listarCatalogos(ContextoSesion ctx) {
        return datos.conContexto(ctx, repositorio::listarCatalogos);
    }

    @Transactional(readOnly = true)
    public Optional<CatalogoOperativoDetalle> consultarCatalogo(String codigo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repositorio.consultarCatalogo(dsl, codigo));
    }

    /** Empty when the catalog does not exist; logically deleted elements are never listed. */
    @Transactional(readOnly = true)
    public Optional<List<ElementoCatalogoOperativo>> listarElementos(
            String codigo, Boolean activo, String termino, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> repositorio
                .idDeCatalogo(dsl, codigo)
                .map(id -> repositorio.listarElementos(dsl, id, codigo, activo, termino)));
    }

    @Transactional
    public Optional<ElementoCatalogoOperativo> crear(
            String codigo, CamposDeElementoCatalogo campos, String motivo, ContextoSesion ctx) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(
                ctx, dsl -> repositorio.idDeCatalogo(dsl, codigo).map(catalogoId -> {
                    UUID id = repositorio
                            .insertar(dsl, catalogoId, campos, ctx.usuarioId(), ahora)
                            .orElseThrow(() -> new ConflictoDeEstado(
                                    CODIGO_REPETIDO,
                                    "Ese código ya existe en el catálogo. Usá otro código.",
                                    Map.of("campo", "codigo")));
                    Fila nueva = releer(dsl, catalogoId, codigo, id.toString());
                    auditar(dsl, ctx, nueva, "CREACION", null, nueva.elemento(), motivo, ahora);
                    return nueva.elemento();
                }));
    }

    @Transactional
    public Optional<ElementoCatalogoOperativo> editar(
            String codigo,
            String clave,
            CamposDeElementoCatalogo campos,
            int version,
            String motivo,
            ContextoSesion ctx) {
        return mutar(codigo, clave, motivo, ctx, "ACTUALIZACION", (dsl, fila, ahora) -> {
            if (!repositorio.editar(dsl, fila.id(), campos, version, ctx.usuarioId(), ahora)) {
                throw new ConflictoDeEstado(
                        VERSION_VIEJA,
                        "Otra persona cambió este elemento antes. Recargá para ver lo último y volvé a intentar.");
            }
        });
    }

    @Transactional
    public Optional<ElementoCatalogoOperativo> actualizarEstado(
            String codigo, String clave, boolean activo, String motivo, ContextoSesion ctx) {
        return mutar(codigo, clave, motivo, ctx, "CAMBIO_ESTADO", (dsl, fila, ahora) -> {
            if (!repositorio.cambiarEstado(dsl, fila.id(), activo, ctx.usuarioId(), ahora)) throw dadoDeBaja();
        });
    }

    @Transactional
    public Optional<ElementoCatalogoOperativo> darDeBaja(
            String codigo, String clave, String motivo, ContextoSesion ctx) {
        return mutar(codigo, clave, motivo, ctx, "ELIMINACION_LOGICA", (dsl, fila, ahora) -> {
            if (!repositorio.darDeBaja(dsl, fila.id(), ctx.usuarioId(), ahora)) throw dadoDeBaja();
        });
    }

    @FunctionalInterface
    private interface Escritura {
        void aplicar(DSLContext dsl, Fila fila, OffsetDateTime ahora);
    }

    private Optional<ElementoCatalogoOperativo> mutar(
            String codigo, String clave, String motivo, ContextoSesion ctx, String accion, Escritura escritura) {
        OffsetDateTime ahora = ahora();
        return datos.conContexto(ctx, dsl -> repositorio
                .idDeCatalogo(dsl, codigo)
                .flatMap(catalogoId -> repositorio.buscar(dsl, catalogoId, codigo, clave))
                .map(antes -> {
                    if (repositorio.estaDadoDeBaja(dsl, antes.id())) throw dadoDeBaja();
                    escritura.aplicar(dsl, antes, ahora);
                    Fila despues = releer(dsl, antes.catalogoId(), codigo, clave);
                    auditar(dsl, ctx, despues, accion, antes.elemento(), despues.elemento(), motivo, ahora);
                    return despues.elemento();
                }));
    }

    private Fila releer(DSLContext dsl, UUID catalogoId, String codigo, String clave) {
        return repositorio.buscar(dsl, catalogoId, codigo, clave).orElseThrow();
    }

    private void auditar(
            DSLContext dsl,
            ContextoSesion ctx,
            Fila fila,
            String accion,
            ElementoCatalogoOperativo antes,
            ElementoCatalogoOperativo despues,
            String motivo,
            OffsetDateTime ahora) {
        bitacora.registrarCambioDeCatalogo(
                dsl,
                ENTIDAD,
                fila.id(),
                accion,
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()),
                antes == null ? null : json(antes),
                json(despues),
                motivo,
                ahora);
    }

    private String json(ElementoCatalogoOperativo e) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("catalogo", e.getCatalogoCodigo());
        v.put("id", e.getId());
        v.put("codigo", e.getCodigo());
        v.put("nombre", e.getNombre());
        v.put("descripcion", e.getDescripcion());
        v.put("orden", e.getOrden());
        v.put("activo", e.getActivo());
        v.put("version", e.getVersion());
        try {
            return mapper.writeValueAsString(v);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("No se pudo serializar el elemento para la bitacora", ex);
        }
    }

    private static ConflictoDeEstado dadoDeBaja() {
        return new ConflictoDeEstado(DADO_DE_BAJA, "Este elemento fue dado de baja y ya no se puede modificar.");
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }
}
