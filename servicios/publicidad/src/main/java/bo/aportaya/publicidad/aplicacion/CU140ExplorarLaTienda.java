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
import bo.aportaya.publicidad.infraestructura.CatalogoDeAliadosRepositorio.Publicacion;
import bo.aportaya.publicidad.infraestructura.CategoriasDeLaTiendaRepositorio;
import bo.aportaya.publicidad.infraestructura.GuardadosRepositorio;
import bo.aportaya.publicidad.infraestructura.PerfilDeSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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

    static final CodigoError CATEGORIA_DESCONOCIDA = CodigoError.de(140, 3);

    private final Datos datos;
    private final CatalogoDeAliadosRepositorio catalogo;
    private final CategoriasDeLaTiendaRepositorio categorias;
    private final PerfilDeSocioRepositorio perfiles;
    private final GuardadosRepositorio guardados;
    private final Reloj reloj;

    public CU140ExplorarLaTienda(
            Datos datos,
            CatalogoDeAliadosRepositorio catalogo,
            CategoriasDeLaTiendaRepositorio categorias,
            PerfilDeSocioRepositorio perfiles,
            GuardadosRepositorio guardados,
            Reloj reloj) {
        this.datos = datos;
        this.catalogo = catalogo;
        this.categorias = categorias;
        this.perfiles = perfiles;
        this.guardados = guardados;
        this.reloj = reloj;
    }

    /** {@code listarCatalogoDeAliados} con los filtros de 1.3.0. */
    @Transactional(readOnly = true)
    public Pagina pagina(Consulta consulta, ContextoSesion ctx) {
        var validada = FiltrosDeLaTienda.validar(consulta);
        return datos.conContexto(ctx, dsl -> buscar(dsl, ctx, validada, consulta.categoria(), consulta.limite()));
    }

    /** {@code listarCatalogoDelSocio}: el catalogo con el socio fijado; vacio (404) si el socio no esta ACTIVO. */
    @Transactional(readOnly = true)
    public Optional<Pagina> catalogoDelSocio(UUID socioId, Consulta consulta, ContextoSesion ctx) {
        var validada = FiltrosDeLaTienda.validar(consulta.conSocio(socioId));
        return datos.conContexto(ctx, dsl -> perfiles.activo(dsl, socioId)
                .map(socio -> buscar(dsl, ctx, validada, consulta.categoria(), consulta.limite())));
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

    private Pagina buscar(
            DSLContext dsl,
            ContextoSesion ctx,
            FiltrosDeLaTienda.Validada validada,
            Optional<String> categoria,
            int limite) {
        Optional<UUID> categoriaId = categoria.map(codigo -> categorias
                .activaPorCodigo(dsl, codigo)
                .orElseThrow(() ->
                        new FiltroInvalido(CATEGORIA_DESCONOCIDA, "Esa categoria no existe o ya no esta disponible.")));
        var filtros = validada.filtros().conCategoria(categoriaId);
        var items = catalogo.buscar(dsl, ahora(), filtros, validada.orden(), validada.posicion(), limite);
        var filas = CU138ConsultarCatalogoDeAliados.filas(dsl, guardados, ctx, items);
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
                ultima.metrosOrden(),
                ultima.id());
        boolean recientes = validada.orden() == OrdenDelCatalogo.RECIENTES;
        return new Pagina(
                filas,
                recientes ? Optional.of(ultima.vigenteDesde()) : Optional.empty(),
                recientes ? Optional.of(ultima.id()) : Optional.empty(),
                Optional.of(cursor.codificar()));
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
            Optional<String> latitud,
            Optional<String> longitud,
            Optional<Integer> radioKm,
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
                    latitud,
                    longitud,
                    radioKm,
                    limite);
        }
    }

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
