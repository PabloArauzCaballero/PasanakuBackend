package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Cabecera;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Vista;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import bo.aportaya.publicidad.socios.dominio.VistaPreviaDeCatalogo;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ImportacionesRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ProductosDelSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-144 · Cargar el catalogo de un socio. Organismo: lee la planilla (y el ZIP), valida cada celda y guarda la vista
 * previa; NADA se crea hasta confirmar. Confirmar (solo una LISTA) crea en UNA transaccion la pieza PENDIENTE de
 * moderacion (CU-112, R-PUB-04) y la publicacion BORRADOR de cada fila, con la precondicion en la escritura: dos
 * confirmaciones simultaneas crean una sola vez (R-PUB-14). ADMIN y VENTAS del socio, o el operador; ATENCION → 403
 * AP-CU147-04; quien no representa al socio → 404 (BOLA). Los archivos van al almacen privado ANTES de la transaccion.
 */
@Service
public class CU144CargarCatalogo {

    public static final int PLANILLA_MAXIMA = 2 * 1024 * 1024;
    public static final long ZIP_MAXIMO = 50L * 1024 * 1024;
    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    private static final String SIN_PERMISO = "AP-CU147-04";

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final ImportacionesRepositorio importaciones;
    private final ExpedienteKybRepositorio expedientes;
    private final ProductosDelSocioRepositorio productos;
    private final LimitesDelPaquete limites;
    private final AlmacenDelSocio almacen;
    private final Reloj reloj;

    public CU144CargarCatalogo(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            ImportacionesRepositorio importaciones,
            ExpedienteKybRepositorio expedientes,
            ProductosDelSocioRepositorio productos,
            LimitesDelPaquete limites,
            AlmacenDelSocio almacen,
            Reloj reloj) {
        this.tx = tx;
        this.roles = roles;
        this.importaciones = importaciones;
        this.expedientes = expedientes;
        this.productos = productos;
        this.limites = limites;
        this.almacen = almacen;
        this.reloj = reloj;
    }

    // ------------------------------------------------------------------ cargar (pasos 2 y 3)

    public Vista cargar(
            UUID socioId, byte[] planilla, byte[] zip, String clave, ContextoSesion ctx, boolean operadorAdmitido) {
        var previa = tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, operadorAdmitido, PermisoDelSocio.PRODUCTOS_EDITAR, SIN_PERMISO);
            String estado = importaciones.estadoDelSocio(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            if ("SUSPENDIDO".equals(estado) || "DADO_DE_BAJA".equals(estado)) {
                throw new ErrorDeNegocio(CodigoError.de(144, 4), "El socio no puede cargar productos en su estado.");
            }
            return importaciones.porClave(dsl, clave);
        });
        if (previa.isPresent()) {
            return mismaClave(previa.get(), socioId, ctx);
        }
        if (planilla == null || planilla.length == 0) {
            throw RechazoDeImportacion.ilegible("Falta la planilla.");
        }
        if (planilla.length > PLANILLA_MAXIMA || (zip != null && zip.length > ZIP_MAXIMO)) {
            throw new ErrorDeSocio(413, "AP-VAL-02", "La planilla pasa de 2 MB o el ZIP de 50 MB.");
        }
        Set<String> categorias =
                tx.en(ctx, dsl -> importaciones.categoriasActivas(dsl).keySet());
        VistaPreviaDeCatalogo.Preparada vista = leer(planilla, zip, categorias);
        String formato = vista.formato();
        List<Fila> filas = vista.filas();
        int conError = vista.conError();
        String estado = conError == 0 && !filas.isEmpty() ? "LISTA" : "CON_ERRORES";
        if ("LISTA".equals(estado)) {
            tx.en(ctx, dsl -> exigirLugar(dsl, socioId, vista.filas()));
        }
        Map<String, byte[]> contenidoImagenes = vista.imagenes();
        Map<String, String> tipos = vista.tipos();
        String carpeta = "socios/" + socioId + "/catalogo";
        String clavePlanilla;
        String claveZip = null;
        try {
            clavePlanilla = almacen.guardar(
                    carpeta, planilla, "XLSX".equals(formato) ? PlanillaDeCatalogo.TIPO_XLSX : TipoRealDeArchivo.CSV);
            if (!contenidoImagenes.isEmpty()) {
                claveZip = almacen.guardar(carpeta, zip, TipoRealDeArchivo.ZIP);
            }
            if ("LISTA".equals(estado)) {
                // Solo una importacion confirmable guarda cada imagen por separado (una vez por nombre).
                Map<String, String> guardadas = new HashMap<>();
                List<Fila> conImagen = new ArrayList<>();
                for (Fila f : filas) {
                    String nombre = f.datos().get("imagen");
                    String claveImagen = guardadas.computeIfAbsent(
                            nombre,
                            n -> almacen.guardar(
                                    "socios/" + socioId + "/productos", contenidoImagenes.get(n), tipos.get(n)));
                    conImagen.add(new Fila(f.numero(), f.estado(), f.datos(), claveImagen, f.errores(), null));
                }
                filas = conImagen;
            }
        } catch (AlmacenDelSocio.AlmacenNoDisponible caido) {
            throw CU143AltaDeSocioConKyb.dependenciaCaida();
        }
        var cabecera = new Cabecera(
                UUID.nameUUIDFromBytes(
                        ("importacion-catalogo:" + clave).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                socioId,
                formato,
                estado,
                filas.size(),
                filas.size() - conError,
                conError,
                clave,
                ctx.usuarioId(),
                ahora(),
                null);
        final List<Fila> aGuardar = filas;
        final String zipGuardado = claveZip;
        try {
            tx.en(ctx, dsl -> {
                importaciones.insertar(dsl, cabecera, clavePlanilla, zipGuardado, aGuardar, ahora());
                return null;
            });
        } catch (RuntimeException falla) {
            if (TransaccionDeSocios.violo(falla, "uq_importacion_catalogo_clave_idempotencia")
                    || TransaccionDeSocios.violo(falla, "pk_importacion_catalogo")) {
                var ganadora =
                        tx.en(ctx, dsl -> importaciones.porClave(dsl, clave)).orElseThrow(() -> falla);
                return mismaClave(ganadora, socioId, ctx);
            }
            throw falla;
        }
        return vistaDe(socioId, cabecera.id(), false, null, 50, ctx);
    }

    // ------------------------------------------------------------------ ver (paso 4)

    public Vista ver(
            UUID socioId,
            UUID importacionId,
            boolean soloConErrores,
            Integer limite,
            String cursor,
            ContextoSesion ctx,
            boolean operadorAdmitido) {
        tx.en(
                ctx,
                dsl -> roles.exigir(dsl, socioId, ctx, operadorAdmitido, PermisoDelSocio.PRODUCTOS_VER, SIN_PERMISO));
        return vistaDe(socioId, importacionId, soloConErrores, cursor, limite == null ? 50 : limite, ctx);
    }

    // ------------------------------------------------------------------ confirmar (paso 5)

    public Vista confirmar(UUID socioId, UUID importacionId, ContextoSesion ctx, boolean operadorAdmitido) {
        tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, operadorAdmitido, PermisoDelSocio.PRODUCTOS_EDITAR, SIN_PERMISO);
            importaciones.deSocio(dsl, socioId, importacionId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (importaciones.confirmar(dsl, importacionId, ctx.usuarioId(), ahora()) != 1) {
                // Se mira DESPUES de escribir: si otra confirmacion gano mientras esta esperaba, la respuesta es la
                // misma.
                String estado = importaciones
                        .deSocio(dsl, socioId, importacionId)
                        .orElseThrow()
                        .estado();
                if ("CONFIRMADA".equals(estado)) {
                    return null;
                }
                String socio = importaciones.estadoDelSocio(dsl, socioId).orElse("");
                if ("LISTA".equals(estado) && !"POSTULADO".equals(socio) && !"ACTIVO".equals(socio)) {
                    throw ErrorDeSocio.noOperable(); // la precondicion de la escritura: el socio no es operable
                }
                throw RechazoDeImportacion.noConfirmable(estado);
            }
            UUID anunciante = importaciones.anuncianteDe(dsl, socioId).orElseGet(() -> {
                expedientes.asegurarAnunciante(
                        dsl, socioId, importaciones.razonSocial(dsl, socioId).orElseThrow(), ahora());
                return importaciones.anuncianteDe(dsl, socioId).orElseThrow();
            });
            Map<String, UUID> categorias = importaciones.categoriasActivas(dsl);
            List<Fila> filas = importaciones.filas(dsl, importacionId, false, 0, PlanillaDeCatalogo.FILAS_MAXIMAS + 1);
            if (filas.stream()
                    .anyMatch(f -> "VALIDA".equals(f.estado())
                            && !categorias.containsKey(f.datos().get("categoria")))) {
                // Una categoria se desactivo despues de cargar: no se crea nada sin categoria (se revierte todo).
                throw ErrorDeSocio.conflicto(
                        "AP-CU144-02", "Una categoria de la planilla ya no esta activa: volve a cargarla.");
            }
            exigirLugar(dsl, socioId, filas);
            for (Fila f : filas) {
                importaciones.crearDeFila(dsl, importacionId, socioId, anunciante, categorias, f, ahora());
            }
            return null;
        });
        return vistaDe(socioId, importacionId, false, null, 50, ctx);
    }

    // ------------------------------------------------------------------ descartar (paso 4)

    public Vista descartar(UUID socioId, UUID importacionId, ContextoSesion ctx, boolean operadorAdmitido) {
        tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, operadorAdmitido, PermisoDelSocio.PRODUCTOS_EDITAR, SIN_PERMISO);
            Cabecera c = importaciones.deSocio(dsl, socioId, importacionId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (importaciones.descartar(dsl, importacionId, ahora()) != 1) {
                String actual = importaciones
                        .deSocio(dsl, socioId, importacionId)
                        .orElse(c)
                        .estado();
                if (!"DESCARTADA".equals(actual)) {
                    throw RechazoDeImportacion.cerrada();
                }
            }
            return null;
        });
        return vistaDe(socioId, importacionId, false, null, 50, ctx);
    }

    // ------------------------------------------------------------------ apoyo

    private VistaPreviaDeCatalogo.Preparada leer(byte[] planilla, byte[] zip, Set<String> categorias) {
        try {
            return VistaPreviaDeCatalogo.preparar(
                    planilla, zip, categorias, reloj.ahora().atZone(LA_PAZ).toLocalDate());
        } catch (PlanillaDeCatalogo.PlanillaInvalida mala) {
            throw RechazoDeImportacion.ilegible(mala.getMessage());
        }
    }

    /** El paquete la admite entera: al confirmar se vuelve a preguntar, porque pudo cambiar desde la vista previa. */
    private Void exigirLugar(DSLContext dsl, UUID socioId, List<Fila> filas) {
        var categorias = filas.stream().map(f -> f.datos().get("categoria")).toList();
        limites.exigirImportacion(dsl, socioId, filas.size(), categorias, () -> productos.vivos(dsl, socioId));
        return null;
    }

    private Vista mismaClave(Cabecera previa, UUID socioId, ContextoSesion ctx) {
        if (!previa.socioId().equals(socioId)) {
            throw new ErrorDeNegocio(CodigoError.de(143, 2), "Esa clave ya identifica otra operacion.");
        }
        return vistaDe(socioId, previa.id(), false, null, 50, ctx);
    }

    private Vista vistaDe(
            UUID socioId, UUID id, boolean soloConErrores, String cursor, int limite, ContextoSesion ctx) {
        if (limite < 1 || limite > 100) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "El limite va de 1 a 100.", Map.of("campo", "limite"));
        }
        int despuesDe;
        try {
            despuesDe = ImportacionDeCatalogo.numeroDelCursor(cursor);
        } catch (IllegalArgumentException malo) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Cursor ilegible.", Map.of("campo", "cursor"));
        }
        return tx.en(ctx, dsl -> {
            Cabecera c = importaciones.deSocio(dsl, socioId, id).orElseThrow(ErrorDeSocio::noEncontrado);
            List<Fila> filas = importaciones.filas(dsl, id, soloConErrores, despuesDe, limite + 1);
            Optional<String> proximo = filas.size() > limite
                    ? Optional.of(String.valueOf(filas.get(limite - 1).numero()))
                    : Optional.empty();
            return new Vista(c, filas.subList(0, Math.min(limite, filas.size())), proximo);
        });
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
