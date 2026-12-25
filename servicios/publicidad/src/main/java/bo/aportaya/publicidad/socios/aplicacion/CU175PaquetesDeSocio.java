package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.BitacoraDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.DifusionDeMiembrosRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.PaquetesDeSocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.PartesDelNegocioRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-175 · Definir los paquetes de productos y habilitarle uno a un negocio aprobado (E7). El contenido y el precio de
 * cada paquete son decisiones de negocio: aca se definen como dato, y se siembra solo GENERAL, sin topes.
 */
@Service
public class CU175PaquetesDeSocio {

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final PaquetesDeSocioRepositorio paquetes;
    private final PartesDelNegocioRepositorio partes;
    private final BitacoraDelSocio bitacora;
    private final DifusionDeMiembrosRepositorio difusion;
    private final Reloj reloj;

    public CU175PaquetesDeSocio(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            PaquetesDeSocioRepositorio paquetes,
            PartesDelNegocioRepositorio partes,
            BitacoraDelSocio bitacora,
            DifusionDeMiembrosRepositorio difusion,
            Reloj reloj) {
        this.tx = tx;
        this.roles = roles;
        this.paquetes = paquetes;
        this.partes = partes;
        this.bitacora = bitacora;
        this.difusion = difusion;
        this.reloj = reloj;
    }

    public List<PaqueteDeSocio> listar(ContextoSesion ctx) {
        return tx.en(ctx, paquetes::todos);
    }

    public List<PaqueteDeSocio.Categoria> categorias(ContextoSesion ctx) {
        return tx.en(ctx, paquetes::categorias);
    }

    /** {@code pedido.id} se ignora: el id sale de la clave, asi que repetir el pedido devuelve el mismo paquete. */
    public PaqueteDeSocio crear(PaqueteDeSocio pedido, String clave, ContextoSesion ctx) {
        UUID id = UUID.nameUUIDFromBytes(("paquete-socio:" + clave).getBytes(StandardCharsets.UTF_8));
        PaqueteDeSocio p = conId(pedido, id);
        try {
            return tx.en(ctx, dsl -> {
                var previo = paquetes.porId(dsl, id);
                if (previo.isPresent()) {
                    return previo.get();
                }
                paquetes.crear(dsl, p, ctx.usuarioId(), ahora());
                categorias(dsl, p);
                bitacora.anotar(
                        dsl, "paquete_socio", id, "CREACION", true, resumen(p), "CU-175: paquete nuevo", ctx, ahora());
                return paquetes.porId(dsl, id).orElseThrow();
            });
        } catch (RuntimeException falla) {
            if (TransaccionDeSocios.violo(falla, "uq_paquete_socio_codigo")) {
                throw new ErrorDeSocio(
                        409, "AP-CU175-03", "Ya hay un paquete con ese codigo.", Map.of("campo", "codigo"));
            }
            throw falla;
        }
    }

    public PaqueteDeSocio editar(PaqueteDeSocio pedido, ContextoSesion ctx) {
        return tx.en(ctx, dsl -> {
            PaqueteDeSocio antes = paquetes.porId(dsl, pedido.id()).orElseThrow(ErrorDeSocio::noEncontrado);
            if (paquetes.editar(dsl, pedido, ctx.usuarioId(), ahora()) != 1) {
                throw ErrorDeSocio.versionVieja("AP-CU175-02");
            }
            if (antes.incluyeChat() != pedido.incluyeChat()) {
                difusion.redifundirPaquete(dsl, pedido.id());
            }
            categorias(dsl, pedido);
            bitacora.anotar(
                    dsl,
                    "paquete_socio",
                    pedido.id(),
                    "CAMBIO_CONFIGURACION",
                    true,
                    resumen(pedido),
                    "CU-175: paquete editado",
                    ctx,
                    ahora());
            return paquetes.porId(dsl, pedido.id()).orElseThrow();
        });
    }

    /** El operador o cualquier usuario del negocio: es lo que explica por que no puede sumar mas. */
    public PaqueteDeSocio.Vigente ver(UUID socioId, ContextoSesion ctx, boolean operador) {
        return tx.en(ctx, dsl -> {
            roles.resolver(dsl, socioId, ctx, operador);
            return paquetes.vigente(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
        });
    }

    public PaqueteDeSocio.Vigente habilitar(
            UUID socioId, UUID paqueteId, String motivo, String clave, ContextoSesion ctx) {
        return tx.en(ctx, dsl -> {
            String estado = paquetes.estadoDelSocioBloqueado(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            var previo = paquetes.paqueteDeLaClave(dsl, socioId, clave);
            if (previo.isPresent()) {
                if (!previo.get().equals(paqueteId)) {
                    throw new ErrorDeNegocio(CodigoError.de(143, 2), "Esa clave ya identifica otra operacion.");
                }
                return paquetes.vigente(dsl, socioId).orElseThrow();
            }
            if (partes.esParte(dsl, socioId, ctx.usuarioId())) {
                throw ErrorDeSocio.rolInsuficiente("AP-CU143-06"); // R-PUB-35: nadie se habilita su propio paquete
            }
            if (!"ACTIVO".equals(estado) && !"SUSPENDIDO".equals(estado)) {
                throw ErrorDeSocio.conflicto(
                        "AP-CU175-04",
                        "Primero hay que aprobar el expediente: recien entonces se habilita un paquete.");
            }
            PaqueteDeSocio p = paquetes.porId(dsl, paqueteId)
                    .filter(x -> "ACTIVO".equals(x.estado()))
                    .orElseThrow(() -> ErrorDeSocio.conflicto("AP-CU175-01", "Ese paquete ya no esta disponible."));
            var vigente = paquetes.vigente(dsl, socioId);
            if (vigente.isPresent() && vigente.get().paquete().id().equals(paqueteId)) {
                return vigente.get(); // ya lo tiene: nada cambia
            }
            paquetes.asignar(dsl, socioId, paqueteId, motivo, clave, ctx.usuarioId(), ahora());
            if (vigente.isEmpty() || vigente.get().paquete().incluyeChat() != p.incluyeChat()) {
                difusion.redifundir(dsl, socioId);
            }
            bitacora.anotar(
                    dsl,
                    "socio_comercial",
                    socioId,
                    "CAMBIO_CONFIGURACION",
                    true,
                    Map.of("paquete", p.codigo(), "paqueteId", paqueteId.toString()),
                    "CU-175: paquete habilitado",
                    ctx,
                    ahora());
            return paquetes.vigente(dsl, socioId).orElseThrow();
        });
    }

    private void categorias(DSLContext dsl, PaqueteDeSocio p) {
        Set<String> codigos = p.todasLasCategorias() ? Set.of() : p.categorias();
        if (!p.todasLasCategorias() && codigos.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(175, 6),
                    "Elegi al menos una categoria, o habilita todas.",
                    Map.of("campo", "categorias"));
        }
        if (paquetes.fijarCategorias(dsl, p.id(), codigos, ahora()) != codigos.size()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(175, 6), "Una de las categorias no existe.", Map.of("campo", "categorias"));
        }
    }

    private static Map<String, Object> resumen(PaqueteDeSocio p) {
        return Map.of(
                "estado", p.estado(),
                "maxProductos", String.valueOf(p.maxProductos()),
                "maxSucursales", String.valueOf(p.maxSucursales()),
                "maxUsuarios", String.valueOf(p.maxUsuarios()),
                "chat", p.incluyeChat(),
                "publicidad", p.incluyePublicidad(),
                "importacion", p.incluyeImportacion(),
                "categorias", p.todasLasCategorias() ? "TODAS" : String.join(",", p.categorias()));
    }

    private static PaqueteDeSocio conId(PaqueteDeSocio p, UUID id) {
        return new PaqueteDeSocio(
                id,
                p.codigo(),
                p.nombre(),
                p.descripcion(),
                p.maxProductos(),
                p.maxSucursales(),
                p.maxUsuarios(),
                p.incluyeChat(),
                p.incluyePublicidad(),
                p.incluyeImportacion(),
                p.todasLasCategorias(),
                p.categorias(),
                "ACTIVO",
                0,
                0);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
