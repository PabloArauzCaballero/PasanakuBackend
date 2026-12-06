package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.Pagina;
import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.dominio.CursorDelCatalogo;
import bo.aportaya.publicidad.dominio.OrdenDelCatalogo;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio.Filtros;
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio.Publicacion;
import bo.aportaya.publicidad.infraestructura.CategoriasDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-140 · explorar la tienda: busqueda, filtros, orden por lista blanca, categorias y la pagina del socio.
 *
 * <p>Solo lectura: ningun saldo se mueve. Todo filtro se valida ANTES de tocar la base (AP-CU140-01..05); la
 * categoria es la unica regla que necesita leer el catalogo interno. Las filas son las mismas de
 * {@link CU138ConsultarCatalogoDeAliados}: una oferta se ve igual por cualquiera de las dos rutas.
 */
@Service
public class CU140ExplorarLaTienda {

    static final CodigoError PRECIO_INVALIDO = CodigoError.de(140, 2);
    static final CodigoError CATEGORIA_DESCONOCIDA = CodigoError.de(140, 3);
    static final CodigoError BUSQUEDA_FUERA_DE_RANGO = CodigoError.de(140, 4);

    private static final Pattern PRECIO = Pattern.compile("^\\d{1,12}\\.\\d{2}$");
    private static final Pattern MARCAS = Pattern.compile("\\p{M}+");

    private final Datos datos;
    private final CatalogoDeAliadosRepositorio catalogo;
    private final CategoriasDeLaTiendaRepositorio categorias;
    private final PerfilDeSocioRepositorio perfiles;
    private final Reloj reloj;

    public CU140ExplorarLaTienda(
            Datos datos,
            CatalogoDeAliadosRepositorio catalogo,
            CategoriasDeLaTiendaRepositorio categorias,
            PerfilDeSocioRepositorio perfiles,
            Reloj reloj) {
        this.datos = datos;
        this.catalogo = catalogo;
        this.categorias = categorias;
        this.perfiles = perfiles;
        this.reloj = reloj;
    }

    /** {@code listarCatalogoDeAliados} con los filtros de 1.3.0. */
    @Transactional(readOnly = true)
    public Pagina pagina(Consulta consulta, ContextoSesion ctx) {
        var validada = validar(consulta);
        return datos.conContexto(ctx, dsl -> buscar(dsl, validada, consulta.categoria(), consulta.limite()));
    }

    /** {@code listarCatalogoDelSocio}: el catalogo con el socio fijado; vacio (404) si el socio no esta ACTIVO. */
    @Transactional(readOnly = true)
    public Optional<Pagina> catalogoDelSocio(UUID socioId, Consulta consulta, ContextoSesion ctx) {
        var validada = validar(consulta.conSocio(socioId));
        return datos.conContexto(ctx, dsl -> perfiles.activo(dsl, socioId)
                .map(socio -> buscar(dsl, validada, consulta.categoria(), consulta.limite())));
    }

    /** {@code listarCategoriasDeLaTienda}: las activas, en el orden del carrusel. */
    @Transactional(readOnly = true)
    public List<Categoria> categorias(ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> categorias.activas(dsl)).stream()
                .map(c -> new Categoria(c.codigo(), c.nombre(), c.orden(), c.iconoClave()))
                .toList();
    }

    /**
     * {@code verPerfilDeSocio}: respuesta minima y estadisticas. Las ventas se cuentan con el rol de sistema porque
     * {@code compra_a_aliado} solo deja ver las propias: son conteos de todas, y la consulta no devuelve filas.
     */
    @Transactional(readOnly = true)
    public Optional<Perfil> perfil(UUID socioId, ContextoSesion ctx) {
        var ahora = ahora();
        return datos.conContexto(ctx, dsl -> perfiles.activo(dsl, socioId).map(socio -> {
            var calificacion = perfiles.calificacion(dsl, socioId);
            var ventas = Datos.comoSistema(dsl, () -> perfiles.ventas(dsl, socioId));
            var vidriera = perfiles.vidriera(dsl, socioId, ahora);
            return new Perfil(
                    socio.id(),
                    socio.nombre(),
                    Optional.ofNullable(socio.logoUrl()),
                    Optional.ofNullable(socio.descripcion()),
                    vidriera.categoriaPrincipal()
                            .map(c -> new CU138ConsultarCatalogoDeAliados.CategoriaDeLaFila(c.codigo(), c.nombre())),
                    calificacion,
                    ventas.confirmadas(),
                    ventas.promedioDeDias(),
                    vidriera.publicacionesActivas());
        }));
    }

    private Pagina buscar(DSLContext dsl, Validada validada, Optional<String> categoria, int limite) {
        Optional<UUID> categoriaId = categoria.map(codigo -> categorias
                .activaPorCodigo(dsl, codigo)
                .orElseThrow(() ->
                        new FiltroInvalido(CATEGORIA_DESCONOCIDA, "Esa categoria no existe o ya no esta disponible.")));
        var filtros = validada.filtros().conCategoria(categoriaId);
        var items = catalogo.buscar(dsl, ahora(), filtros, validada.orden(), validada.posicion(), limite);
        var filas = items.stream().map(CU138ConsultarCatalogoDeAliados::fila).toList();
        if (items.size() < limite) {
            return new Pagina(filas, Optional.empty(), Optional.empty(), Optional.empty());
        }
        Publicacion ultima = items.get(items.size() - 1);
        var cursor = CursorDelCatalogo.despuesDe(
                validada.orden(),
                validada.huella(),
                ultima.vigenteDesde(),
                ultima.precio(),
                ultima.promedioOrden(),
                ultima.calificacion().cantidad(),
                ultima.id());
        boolean recientes = validada.orden() == OrdenDelCatalogo.RECIENTES;
        return new Pagina(
                filas,
                recientes ? Optional.of(ultima.vigenteDesde()) : Optional.empty(),
                recientes ? Optional.of(ultima.id()) : Optional.empty(),
                Optional.of(cursor.codificar()));
    }

    /**
     * Las reglas que no necesitan la base, en el orden del CU: orden (01), precios (02), busqueda (04) y cursor
     * (05). Un pedido invalido no llega a abrir la consulta.
     */
    static Validada validar(Consulta c) {
        OrdenDelCatalogo orden = traducir(() -> OrdenDelCatalogo.de(c.orden().orElse(null)));
        Optional<BigDecimal> min = c.precioMin().map(CU140ExplorarLaTienda::precio);
        Optional<BigDecimal> max = c.precioMax().map(CU140ExplorarLaTienda::precio);
        if (min.isPresent() && max.isPresent() && min.get().compareTo(max.get()) > 0) {
            throw new FiltroInvalido(PRECIO_INVALIDO, "El precio minimo no puede ser mayor que el maximo.");
        }
        Optional<String> normalizada = c.q().map(CU140ExplorarLaTienda::normalizar);
        normalizada.ifPresent(n -> {
            int largo = n.codePointCount(0, n.length());
            if (largo < 2 || largo > 80) {
                throw new FiltroInvalido(BUSQUEDA_FUERA_DE_RANGO, "Escribi entre 2 y 80 letras para buscar.");
            }
        });
        var filtros = new Filtros(
                c.q().map(q -> Filtros.escaparComodines(q.strip())),
                Optional.empty(),
                c.socio(),
                min,
                max,
                c.entregaMaxDias(),
                c.calificacionMin());
        // La categoria entra a la huella por su CODIGO: el id se resuelve despues, contra la base.
        String huella = CursorDelCatalogo.huellaDe(
                normalizada, c.categoria(), c.socio(), min, max, c.entregaMaxDias(), c.calificacionMin());
        boolean cursorViejo = c.despuesDeFecha().isPresent() || c.despuesDeId().isPresent();
        Optional<List<Object>> posicion;
        if (c.cursor().isPresent()) {
            if (cursorViejo) {
                throw cursorInvalido();
            }
            posicion =
                    Optional.of(traducir(() -> CursorDelCatalogo.leer(c.cursor().get(), orden, huella))
                            .claves());
        } else if (cursorViejo) {
            if (orden != OrdenDelCatalogo.RECIENTES
                    || c.despuesDeFecha().isEmpty()
                    || c.despuesDeId().isEmpty()) {
                throw cursorInvalido();
            }
            posicion = Optional.of(
                    List.of(c.despuesDeFecha().get(), c.despuesDeId().get()));
        } else {
            posicion = Optional.empty();
        }
        return new Validada(orden, filtros, huella, posicion);
    }

    /** Sin acentos, sin mayusculas y sin espacios en los bordes: para medir {@code q} (R-PUB-09). */
    static String normalizar(String texto) {
        return MARCAS.matcher(Normalizer.normalize(texto.strip(), Normalizer.Form.NFD))
                .replaceAll("")
                .toLowerCase(Locale.ROOT);
    }

    private static BigDecimal precio(String texto) {
        if (!PRECIO.matcher(texto).matches()) {
            throw new FiltroInvalido(PRECIO_INVALIDO, "El precio va con dos decimales, por ejemplo 120.50.");
        }
        return new BigDecimal(texto);
    }

    /** Los atomos de dominio rechazan con ErrorDeNegocio (422 en el resto del servicio); aca es un 400 del filtro. */
    private static <T> T traducir(Supplier<T> paso) {
        try {
            return paso.get();
        } catch (FiltroInvalido e) {
            throw e;
        } catch (ErrorDeNegocio e) {
            throw new FiltroInvalido(e.codigo(), e.getMessage());
        }
    }

    private static FiltroInvalido cursorInvalido() {
        return new FiltroInvalido(
                CursorDelCatalogo.INVALIDO, "Esa pagina ya no corresponde a lo que estas viendo. Volve al principio.");
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }

    /** Lo que pide la persona, tal cual llega del contrato (los tipos y rangos ya los valido la interfaz generada). */
    public record Consulta(
            Optional<String> q,
            Optional<String> categoria,
            Optional<UUID> socio,
            Optional<String> precioMin,
            Optional<String> precioMax,
            Optional<Integer> entregaMaxDias,
            Optional<Integer> calificacionMin,
            Optional<String> orden,
            Optional<String> cursor,
            Optional<OffsetDateTime> despuesDeFecha,
            Optional<UUID> despuesDeId,
            int limite) {

        /** La misma consulta con el socio fijado ({@code listarCatalogoDelSocio}). */
        public Consulta conSocio(UUID socioId) {
            return new Consulta(
                    q,
                    categoria,
                    Optional.of(socioId),
                    precioMin,
                    precioMax,
                    entregaMaxDias,
                    calificacionMin,
                    orden,
                    cursor,
                    despuesDeFecha,
                    despuesDeId,
                    limite);
        }
    }

    record Validada(OrdenDelCatalogo orden, Filtros filtros, String huella, Optional<List<Object>> posicion) {}

    public record Categoria(String codigo, String nombre, int orden, String iconoClave) {}

    public record Perfil(
            UUID socioId,
            String nombre,
            Optional<String> logoUrl,
            Optional<String> descripcion,
            Optional<CU138ConsultarCatalogoDeAliados.CategoriaDeLaFila> categoriaPrincipal,
            CalificacionAgregada calificacion,
            long ventasConfirmadas,
            Optional<String> entregaPromedioDias,
            long publicacionesActivas) {}

    /**
     * Un filtro de CU-140 que no se puede cumplir: 400 con su AP-CU140-0x (contrato 1.3.0), no el 422 de una regla
     * de negocio. Lo traduce {@code RutasDeLaTienda}.
     */
    public static final class FiltroInvalido extends ErrorDeNegocio {

        private static final long serialVersionUID = 1L;

        public FiltroInvalido(CodigoError codigo, String mensaje) {
            super(codigo, mensaje);
        }
    }
}
