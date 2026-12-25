package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.Consulta;
import bo.aportaya.publicidad.aplicacion.CU140ExplorarLaTienda.FiltroInvalido;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeCategorias;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PerfilPublicoDeSocio;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * CU-140 · las rutas de la tienda (MKT Ola 1, contrato 1.3.0): catalogo con filtros, categorias, perfil publico del
 * socio y su catalogo. Aparte de {@link PublicidadController} (al limite de largo del barrido) y de las rutas de otro
 * lote (regla 70.4.9). Mismo patron que {@link RutasDeComprasAAliados}: las dependencias entran por setter, el
 * constructor del controlador no cambia. Traduce y delega.
 *
 * <p>Un filtro que no se puede cumplir es 400 con su AP-CU140-0x (el contrato lo declara 400, no el 422 de una regla
 * de negocio): lo traduce el manejador de esta clase, que Spring prioriza sobre el global solo para este controlador.
 * Un socio que no existe o no esta ACTIVO es 404 igual en los dos casos, sin contar por que.
 */
abstract class RutasDeLaTienda extends RutasDeGuardadosEImagenes {

    private SesionDeLaPeticion sesionDeLaTienda;
    private ObjectProvider<CU138ConsultarCatalogoDeAliados> cu138;
    private ObjectProvider<CU140ExplorarLaTienda> cu140;

    /** Por setter: el constructor de {@link PublicidadController} no cambia (mismo patron que las compras). */
    @Autowired
    void conTienda(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU138ConsultarCatalogoDeAliados> cu138,
            ObjectProvider<CU140ExplorarLaTienda> cu140) {
        this.sesionDeLaTienda = sesion;
        this.cu138 = cu138;
        this.cu140 = cu140;
    }

    /**
     * Tienda de aliados (CORR-C H4) con los filtros de CU-140. Sin ningun filtro nuevo (y con el orden por omision)
     * responde como en 1.1.0, por CU-138. La firma (15 parametros) la fija el contrato.
     */
    @SuppressWarnings("java:S107")
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeCatalogo> listarCatalogoDeAliados(
            Integer limite,
            OffsetDateTime fecha,
            UUID id,
            String q,
            String categoria,
            UUID socio,
            String precioMin,
            String precioMax,
            Integer entregaMaxDias,
            Integer calificacionMin,
            String orden,
            String cursor,
            String lat,
            String lon,
            Integer radioKm) {
        boolean usaFiltrosDeLaOla1 = q != null
                || categoria != null
                || socio != null
                || precioMin != null
                || precioMax != null
                || entregaMaxDias != null
                || calificacionMin != null
                || cursor != null
                || lat != null
                || lon != null
                || radioKm != null
                || (orden != null && !"RECIENTES".equals(orden));
        if (!usaFiltrosDeLaOla1) {
            return ResponseEntity.ok(
                    new CatalogoDeAliadosWeb(cu138.getObject()).pagina(limite, fecha, id, sesionDeLaTienda.actual()));
        }
        var consulta = new Consulta(
                Optional.ofNullable(q),
                Optional.ofNullable(categoria),
                Optional.ofNullable(socio),
                Optional.ofNullable(precioMin),
                Optional.ofNullable(precioMax),
                Optional.ofNullable(entregaMaxDias),
                Optional.ofNullable(calificacionMin),
                Optional.ofNullable(orden),
                Optional.ofNullable(cursor),
                Optional.ofNullable(fecha),
                Optional.ofNullable(id),
                Optional.ofNullable(lat),
                Optional.ofNullable(lon),
                Optional.ofNullable(radioKm),
                limite);
        return ResponseEntity.ok(CatalogoDeAliadosWeb.tienda(cu140.getObject(), consulta, sesionDeLaTienda.actual()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<ListaDeCategorias> listarCategoriasDeLaTienda() {
        Traza.marcarCasoDeUso("CU-140", "categorias");
        return ResponseEntity.ok(
                CatalogoDeAliadosWeb.categorias(cu140.getObject().categorias(sesionDeLaTienda.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PerfilPublicoDeSocio> verPerfilDeSocio(UUID socioId) {
        Traza.marcarCasoDeUso("CU-140", socioId.toString());
        return cu140.getObject()
                .perfil(socioId, sesionDeLaTienda.actual())
                .map(CatalogoDeAliadosWeb::perfil)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    // La firma (13 parametros) la fija la interfaz generada del contrato.
    @SuppressWarnings("java:S107")
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeCatalogo> listarCatalogoDelSocio(
            UUID socioId,
            Integer limite,
            String q,
            String categoria,
            String precioMin,
            String precioMax,
            Integer entregaMaxDias,
            Integer calificacionMin,
            String orden,
            String cursor,
            String lat,
            String lon,
            Integer radioKm) {
        var consulta = new Consulta(
                Optional.ofNullable(q),
                Optional.ofNullable(categoria),
                Optional.empty(),
                Optional.ofNullable(precioMin),
                Optional.ofNullable(precioMax),
                Optional.ofNullable(entregaMaxDias),
                Optional.ofNullable(calificacionMin),
                Optional.ofNullable(orden),
                Optional.ofNullable(cursor),
                Optional.empty(),
                Optional.empty(),
                Optional.ofNullable(lat),
                Optional.ofNullable(lon),
                Optional.ofNullable(radioKm),
                limite);
        return CatalogoDeAliadosWeb.delSocio(cu140.getObject(), socioId, consulta, sesionDeLaTienda.actual())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).build());
    }

    /** AP-CU140-01..06 · 400 del contrato 1.3.0, con el mensaje para la persona y la traza; nada de SQL ni entrada. */
    @ExceptionHandler(FiltroInvalido.class)
    ResponseEntity<ErrorApi> filtroInvalido(FiltroInvalido e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }
}
