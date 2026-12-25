package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.CategoriaDeLaFila;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.Pagina;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Categoria;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Perfil;
import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.web.generado.modelo.AliadoDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.CalificacionDetallada;
import bo.aportaya.publicidad.web.generado.modelo.CalificacionDetalladaDistribucion;
import bo.aportaya.publicidad.web.generado.modelo.CalificacionResumida;
import bo.aportaya.publicidad.web.generado.modelo.CategoriaDeLaTienda;
import bo.aportaya.publicidad.web.generado.modelo.CategoriaResumida;
import bo.aportaya.publicidad.web.generado.modelo.CercaniaDeLaOferta;
import bo.aportaya.publicidad.web.generado.modelo.FotoDeLaTienda;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeCategorias;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PerfilPublicoDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.PrecioDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PublicacionDelCatalogo;
import jakarta.validation.ConstraintViolationException;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * El catalogo de aliados (CORR-C H4) y la tienda de CU-140: traduce y delega, como {@link ListadosDePublicidadWeb}.
 *
 * <p>Un cursor a medias es entrada mal formada (400 AP-VAL-02 del manejador comun), no una regla
 * de negocio: no hace falta un codigo de CU para decir que faltan datos del pedido.
 *
 * <p>Sin ningun filtro de 1.3.0 el pedido va por CU-138 y responde como en 1.1.0 (mas los campos aditivos); con
 * alguno, por CU-140. Las dos rutas devuelven la misma fila, asi que una tarjeta no cambia segun por donde llego.
 */
final class CatalogoDeAliadosWeb {

    private final CU138ConsultarCatalogoDeAliados catalogo;

    CatalogoDeAliadosWeb(CU138ConsultarCatalogoDeAliados catalogo) {
        this.catalogo = catalogo;
    }

    PaginaDeCatalogo pagina(Integer limite, OffsetDateTime fecha, UUID id, ContextoSesion ctx) {
        Traza.marcarCasoDeUso("CATALOGO-ALIADOS", "listado");
        exigirCursorCompleto(fecha, id);
        return salida(catalogo.pagina(Optional.ofNullable(fecha), Optional.ofNullable(id), limite, ctx));
    }

    Optional<PublicacionDelCatalogo> una(UUID publicacionId, ContextoSesion ctx) {
        Traza.marcarCasoDeUso("CATALOGO-ALIADOS", publicacionId.toString());
        return catalogo.una(publicacionId, ctx).map(CatalogoDeAliadosWeb::publicacion);
    }

    /** CU-140 · el catalogo con filtros, busqueda y orden. */
    static PaginaDeCatalogo tienda(CU140ExplorarLaTienda cu140, Consulta consulta, ContextoSesion ctx) {
        Traza.marcarCasoDeUso("CU-140", "catalogo");
        exigirCursorCompleto(
                consulta.despuesDeFecha().orElse(null), consulta.despuesDeId().orElse(null));
        return salida(cu140.pagina(consulta, ctx));
    }

    /** CU-140 · el catalogo de un socio; vacio si el socio no existe o no esta ACTIVO (404). */
    static Optional<PaginaDeCatalogo> delSocio(
            CU140ExplorarLaTienda cu140, UUID socioId, Consulta consulta, ContextoSesion ctx) {
        Traza.marcarCasoDeUso("CU-140", socioId.toString());
        return cu140.catalogoDelSocio(socioId, consulta, ctx).map(CatalogoDeAliadosWeb::salida);
    }

    static ListaDeCategorias categorias(List<Categoria> categorias) {
        var lista = new ListaDeCategorias();
        lista.setItems(categorias.stream()
                .map(c -> {
                    var r = new CategoriaDeLaTienda();
                    r.setCodigo(c.codigo());
                    r.setNombre(c.nombre());
                    r.setOrden(c.orden());
                    r.setIconoClave(c.iconoClave());
                    return r;
                })
                .toList());
        return lista;
    }

    /** Respuesta minima (regla 90.1.8): ni documento, ni contacto, ni representantes, ni compradores. */
    static PerfilPublicoDeSocio perfil(Perfil p) {
        var r = new PerfilPublicoDeSocio();
        r.setSocioId(p.socioId());
        r.setNombre(p.nombre());
        r.setLogoUrl(p.logoUrl().orElse(null));
        r.setDescripcion(p.descripcion().orElse(null));
        r.setCategoriaPrincipal(
                p.categoriaPrincipal().map(CatalogoDeAliadosWeb::categoria).orElse(null));
        r.setCalificacion(detallada(p.calificacion()));
        r.setVentasConfirmadas(Math.toIntExact(p.ventasConfirmadas()));
        r.setEntregaPromedioDias(p.entregaPromedioDias().orElse(null));
        r.setPublicacionesActivas(Math.toIntExact(p.publicacionesActivas()));
        return r;
    }

    private static void exigirCursorCompleto(OffsetDateTime fecha, UUID id) {
        if ((fecha == null) != (id == null)) {
            throw new ConstraintViolationException("cursor a medias", Set.of());
        }
    }

    private static PaginaDeCatalogo salida(Pagina pagina) {
        var salida = new PaginaDeCatalogo();
        salida.setItems(
                pagina.items().stream().map(CatalogoDeAliadosWeb::publicacion).toList());
        salida.setProximoFecha(pagina.proximoFecha().orElse(null));
        salida.setProximoId(pagina.proximoId().orElse(null));
        salida.setProximoCursor(pagina.proximoCursor().orElse(null));
        return salida;
    }

    static PublicacionDelCatalogo publicacion(FilaDelCatalogo p) {
        var aliado = new AliadoDelCatalogo();
        aliado.setSocioId(p.socioId());
        aliado.setNombre(p.nombreDelSocio());
        aliado.setLogoUrl(p.logoDelSocio().orElse(null));
        var precio = new PrecioDelCatalogo();
        precio.setMonto(p.precio().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        precio.setMoneda(PrecioDelCatalogo.MonedaEnum.fromValue(p.moneda()));
        var calificacion = new CalificacionResumida();
        calificacion.setPromedio(p.calificacion().promedio().orElse(null));
        calificacion.setCantidad(Math.toIntExact(p.calificacion().cantidad()));
        var r = new PublicacionDelCatalogo();
        r.setPublicacionId(p.publicacionId());
        r.setAliado(aliado);
        r.setTitulo(p.titulo());
        r.setDescripcion(p.descripcion().orElse(null));
        r.setImagenUrl(p.imagenUrl().orElse(null));
        r.setPrecio(precio);
        r.setEntregaEstimadaDias(p.entregaEstimadaDias());
        r.setPublicadaDesde(p.publicadaDesde());
        r.setVigenteHasta(p.vigenteHasta().orElse(null));
        r.setCategoria(p.categoria().map(CatalogoDeAliadosWeb::categoria).orElse(null));
        r.setCalificacion(calificacion);
        r.setGuardada(p.guardada());
        r.setCercania(p.cercana().map(CatalogoDeAliadosWeb::cercania).orElse(null));
        r.setFotos(
                p.fotos().isEmpty()
                        ? null
                        : p.fotos().stream()
                                .map(f -> new FotoDeLaTienda(f.url())
                                        .textoAlternativo(f.textoAlternativo().orElse(null)))
                                .toList());
        return r;
    }

    /** Kilometros enteros hacia arriba: la posicion pedida es aproximada y mas detalle seria falso. */
    private static CercaniaDeLaOferta cercania(CU138ConsultarCatalogoDeAliados.Cercana c) {
        return new CercaniaDeLaOferta(
                c.sucursalId(), c.nombre(), c.ciudad(), Math.max(1, Math.ceilDiv(c.metros(), 1000)));
    }

    private static CategoriaResumida categoria(CategoriaDeLaFila c) {
        var r = new CategoriaResumida();
        r.setCodigo(c.codigo());
        r.setNombre(c.nombre());
        return r;
    }

    private static CalificacionDetallada detallada(CalificacionAgregada a) {
        var distribucion = new CalificacionDetalladaDistribucion();
        distribucion.set1(Math.toIntExact(a.uno()));
        distribucion.set2(Math.toIntExact(a.dos()));
        distribucion.set3(Math.toIntExact(a.tres()));
        distribucion.set4(Math.toIntExact(a.cuatro()));
        distribucion.set5(Math.toIntExact(a.cinco()));
        var r = new CalificacionDetallada();
        r.setPromedio(a.promedio().orElse(null));
        r.setCantidad(Math.toIntExact(a.cantidad()));
        r.setDistribucion(distribucion);
        return r;
    }
}
