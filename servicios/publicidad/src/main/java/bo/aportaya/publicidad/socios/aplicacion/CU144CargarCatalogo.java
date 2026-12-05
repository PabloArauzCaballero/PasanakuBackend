package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Cabecera;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Fila;
import bo.aportaya.publicidad.socios.dominio.ImportacionDeCatalogo.Vista;
import bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import bo.aportaya.publicidad.socios.dominio.ValidadorDeFila;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ImportacionesRepositorio;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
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
    static final int IMAGEN_MAXIMA = 5 * 1024 * 1024;
    static final long IMAGENES_DESCOMPRIMIDAS_MAXIMO = 200L * 1024 * 1024;
    private static final Set<String> IMAGENES =
            Set.of(TipoRealDeArchivo.JPEG, TipoRealDeArchivo.PNG, TipoRealDeArchivo.WEBP);
    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final ImportacionesRepositorio importaciones;
    private final ExpedienteKybRepositorio expedientes;
    private final AlmacenDelSocio almacen;
    private final Reloj reloj;

    public CU144CargarCatalogo(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            ImportacionesRepositorio importaciones,
            ExpedienteKybRepositorio expedientes,
            AlmacenDelSocio almacen,
            Reloj reloj) {
        this.tx = tx;
        this.roles = roles;
        this.importaciones = importaciones;
        this.expedientes = expedientes;
        this.almacen = almacen;
        this.reloj = reloj;
    }

    // ------------------------------------------------------------------ cargar (pasos 2 y 3)

    public Vista cargar(
            UUID socioId, byte[] planilla, byte[] zip, String clave, ContextoSesion ctx, boolean operadorAdmitido) {
        var previa = tx.en(ctx, dsl -> {
            gestiona(dsl, socioId, ctx, operadorAdmitido);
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
            throw ilegible("Falta la planilla.");
        }
        if (planilla.length > PLANILLA_MAXIMA || (zip != null && zip.length > ZIP_MAXIMO)) {
            throw new ErrorDeSocio(413, "AP-VAL-02", "La planilla pasa de 2 MB o el ZIP de 50 MB.");
        }
        String formato = TipoRealDeArchivo.de(planilla)
                .map(t -> TipoRealDeArchivo.ZIP.equals(t) ? "XLSX" : TipoRealDeArchivo.CSV.equals(t) ? "CSV" : null)
                .orElseThrow(() -> ilegible("La planilla no es CSV ni XLSX."));
        List<Map<String, String>> leidas;
        try {
            leidas = PlanillaDeCatalogo.leer(planilla, formato);
        } catch (PlanillaDeCatalogo.PlanillaInvalida mala) {
            throw ilegible(mala.getMessage());
        }
        Map<String, byte[]> contenidoImagenes = zip == null || zip.length == 0 ? Map.of() : imagenesDelZip(zip);
        Map<String, String> tipos = new HashMap<>();
        contenidoImagenes.forEach((n, b) ->
                tipos.put(n, TipoRealDeArchivo.de(b).filter(IMAGENES::contains).orElse(null)));
        Set<String> categorias =
                tx.en(ctx, dsl -> importaciones.categoriasActivas(dsl).keySet());
        LocalDate hoy = reloj.ahora().atZone(LA_PAZ).toLocalDate();
        List<Fila> filas = new ArrayList<>();
        Set<String> titulos = new HashSet<>();
        int conError = 0;
        for (int i = 0; i < leidas.size(); i++) {
            var datos = leidas.get(i);
            var errores = ValidadorDeFila.validar(datos, categorias, tipos, titulos, hoy);
            if (datos.get("titulo") != null) {
                titulos.add(datos.get("titulo").toLowerCase(Locale.ROOT));
            }
            conError += errores.isEmpty() ? 0 : 1;
            filas.add(new Fila(i + 1, errores.isEmpty() ? "VALIDA" : "CON_ERROR", datos, null, errores, null));
        }
        String estado = conError == 0 && !filas.isEmpty() ? "LISTA" : "CON_ERRORES";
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
        tx.en(ctx, dsl -> gestiona(dsl, socioId, ctx, operadorAdmitido));
        return vistaDe(socioId, importacionId, soloConErrores, cursor, limite == null ? 50 : limite, ctx);
    }

    // ------------------------------------------------------------------ confirmar (paso 5)

    public Vista confirmar(UUID socioId, UUID importacionId, ContextoSesion ctx, boolean operadorAdmitido) {
        tx.en(ctx, dsl -> {
            gestiona(dsl, socioId, ctx, operadorAdmitido);
            Cabecera c = importaciones.deSocio(dsl, socioId, importacionId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (importaciones.confirmar(dsl, importacionId, ctx.usuarioId(), ahora()) != 1) {
                if ("CONFIRMADA".equals(c.estado())) {
                    return null; // repetida: la misma respuesta
                }
                throw noConfirmable(importaciones
                        .deSocio(dsl, socioId, importacionId)
                        .orElse(c)
                        .estado());
            }
            UUID anunciante = importaciones.anuncianteDe(dsl, socioId).orElseGet(() -> {
                expedientes.asegurarAnunciante(
                        dsl, socioId, importaciones.razonSocial(dsl, socioId).orElseThrow(), ahora());
                return importaciones.anuncianteDe(dsl, socioId).orElseThrow();
            });
            Map<String, UUID> categorias = importaciones.categoriasActivas(dsl);
            for (Fila f : importaciones.filas(dsl, importacionId, false, 0, PlanillaDeCatalogo.FILAS_MAXIMAS + 1)) {
                crear(dsl, importacionId, socioId, anunciante, categorias, f);
            }
            return null;
        });
        return vistaDe(socioId, importacionId, false, null, 50, ctx);
    }

    // ------------------------------------------------------------------ descartar (paso 4)

    public Vista descartar(UUID socioId, UUID importacionId, ContextoSesion ctx, boolean operadorAdmitido) {
        tx.en(ctx, dsl -> {
            gestiona(dsl, socioId, ctx, operadorAdmitido);
            Cabecera c = importaciones.deSocio(dsl, socioId, importacionId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (importaciones.descartar(dsl, importacionId, ahora()) != 1) {
                String actual = importaciones
                        .deSocio(dsl, socioId, importacionId)
                        .orElse(c)
                        .estado();
                if (!"DESCARTADA".equals(actual)) {
                    throw cerrada();
                }
            }
            return null;
        });
        return vistaDe(socioId, importacionId, false, null, 50, ctx);
    }

    // ------------------------------------------------------------------ apoyo

    private void crear(
            DSLContext dsl, UUID importacionId, UUID socioId, UUID anunciante, Map<String, UUID> categorias, Fila f) {
        if (!"VALIDA".equals(f.estado())) {
            return;
        }
        var d = f.datos();
        String hasta = d.get("vigenteHasta");
        importaciones.crearProducto(
                dsl,
                importacionId,
                f.numero(),
                socioId,
                anunciante,
                d.get("titulo"),
                d.get("texto"),
                f.claveImagen(),
                categorias.get(d.get("categoria")),
                new BigDecimal(d.get("precio")),
                Integer.parseInt(d.get("entregaEstimadaDias")),
                d.get("stock") == null ? null : Integer.valueOf(d.get("stock")),
                hasta == null
                        ? null
                        : LocalDate.parse(hasta)
                                .plusDays(1)
                                .atStartOfDay(LA_PAZ)
                                .toOffsetDateTime(),
                ahora());
    }

    private RolDelSocio gestiona(DSLContext dsl, UUID socioId, ContextoSesion ctx, boolean operadorAdmitido) {
        RolDelSocio rol = roles.resolver(dsl, socioId, ctx, operadorAdmitido);
        if (!rol.gestionaProductos()) {
            throw ErrorDeSocio.rolInsuficiente("AP-CU147-04");
        }
        return rol;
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
        int despuesDe = numeroDelCursor(cursor);
        return tx.en(ctx, dsl -> {
            Cabecera c = importaciones.deSocio(dsl, socioId, id).orElseThrow(ErrorDeSocio::noEncontrado);
            List<Fila> filas = importaciones.filas(dsl, id, soloConErrores, despuesDe, limite + 1);
            Optional<String> proximo = filas.size() > limite
                    ? Optional.of(String.valueOf(filas.get(limite - 1).numero()))
                    : Optional.empty();
            return new Vista(c, filas.subList(0, Math.min(limite, filas.size())), proximo);
        });
    }

    private static int numeroDelCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return 0;
        }
        try {
            int n = Integer.parseInt(cursor.trim());
            if (n < 0) {
                throw new NumberFormatException();
            }
            return n;
        } catch (NumberFormatException malo) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Cursor ilegible.", Map.of("campo", "cursor"));
        }
    }

    /** Nombre → bytes de cada imagen del ZIP, con topes por imagen y en total (bomba ZIP → planilla ilegible). */
    static Map<String, byte[]> imagenesDelZip(byte[] zip) {
        if (TipoRealDeArchivo.de(zip).filter(TipoRealDeArchivo.ZIP::equals).isEmpty()) {
            throw ilegible("El archivo de imagenes no es un ZIP.");
        }
        Map<String, byte[]> salida = new HashMap<>();
        long total = 0;
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                if (e.isDirectory()) {
                    continue;
                }
                String nombre = e.getName().substring(e.getName().lastIndexOf('/') + 1);
                byte[] b;
                try {
                    b = PlanillaDeCatalogo.leerAcotado(in, IMAGEN_MAXIMA);
                } catch (PlanillaDeCatalogo.PlanillaInvalida grande) {
                    salida.put(nombre, new byte[0]); // demasiado grande: IMAGEN_NO_ADMITIDA en su celda
                    continue;
                }
                total += b.length;
                if (total > IMAGENES_DESCOMPRIMIDAS_MAXIMO) {
                    throw ilegible("El ZIP descomprimido es demasiado grande.");
                }
                salida.put(nombre, b);
            }
        } catch (IOException e) {
            throw ilegible("El ZIP de imagenes no se puede leer.");
        }
        return salida;
    }

    private static ErrorDeNegocio ilegible(String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(144, 1), mensaje);
    }

    private static ErrorDeSocio noConfirmable(String estado) {
        return "CON_ERRORES".equals(estado)
                ? ErrorDeSocio.conflicto(
                        "AP-CU144-02", "La importacion tiene errores: corregi la planilla y volve a subirla.")
                : cerrada();
    }

    private static ErrorDeSocio cerrada() {
        return ErrorDeSocio.conflicto("AP-CU144-03", "La importacion ya esta cerrada.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
