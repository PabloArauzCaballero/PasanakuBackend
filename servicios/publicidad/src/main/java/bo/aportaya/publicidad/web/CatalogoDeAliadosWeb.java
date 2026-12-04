package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados.FilaDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.AliadoDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PrecioDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PublicacionDelCatalogo;
import jakarta.validation.ConstraintViolationException;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * El catalogo de aliados (CORR-C H4): traduce y delega, como {@link ListadosDePublicidadWeb}.
 *
 * <p>Un cursor a medias es entrada mal formada (400 AP-VAL-02 del manejador comun), no una regla
 * de negocio: no hace falta un codigo de CU para decir que faltan datos del pedido.
 */
final class CatalogoDeAliadosWeb {

    private final CU138ConsultarCatalogoDeAliados catalogo;

    CatalogoDeAliadosWeb(CU138ConsultarCatalogoDeAliados catalogo) {
        this.catalogo = catalogo;
    }

    PaginaDeCatalogo pagina(Integer limite, OffsetDateTime fecha, UUID id, ContextoSesion ctx) {
        Traza.marcarCasoDeUso("CATALOGO-ALIADOS", "listado");
        if ((fecha == null) != (id == null)) {
            throw new ConstraintViolationException("cursor a medias", Set.of());
        }
        var pagina = catalogo.pagina(Optional.ofNullable(fecha), Optional.ofNullable(id), limite, ctx);
        var salida = new PaginaDeCatalogo();
        salida.setItems(
                pagina.items().stream().map(CatalogoDeAliadosWeb::publicacion).toList());
        salida.setProximoFecha(pagina.proximoFecha().orElse(null));
        salida.setProximoId(pagina.proximoId().orElse(null));
        return salida;
    }

    Optional<PublicacionDelCatalogo> una(UUID publicacionId, ContextoSesion ctx) {
        Traza.marcarCasoDeUso("CATALOGO-ALIADOS", publicacionId.toString());
        return catalogo.una(publicacionId, ctx).map(CatalogoDeAliadosWeb::publicacion);
    }

    private static PublicacionDelCatalogo publicacion(FilaDelCatalogo p) {
        var aliado = new AliadoDelCatalogo();
        aliado.setSocioId(p.socioId());
        aliado.setNombre(p.nombreDelSocio());
        var precio = new PrecioDelCatalogo();
        precio.setMonto(p.precio().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        precio.setMoneda(PrecioDelCatalogo.MonedaEnum.fromValue(p.moneda()));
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
        return r;
    }
}
