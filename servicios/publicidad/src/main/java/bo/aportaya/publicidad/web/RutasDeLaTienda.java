package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.publicidad.aplicacion.CU138ConsultarCatalogoDeAliados;
import bo.aportaya.publicidad.web.generado.PublicidadApi;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeCategorias;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PerfilPublicoDeSocio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-140 · las rutas nuevas de la tienda (MKT Ola 1, contrato 1.3.0): categorias, perfil publico del socio y su
 * catalogo. Aparte de {@link PublicidadController} para que el lote L1 las implemente sin tocar el archivo de otro
 * lote (lotes disjuntos en archivos, regla 70.4.9). Mismo patron que {@link RutasDeComprasAAliados}: las
 * dependencias entran por setter, el constructor del controlador no cambia.
 *
 * <p>Tambien vive aca {@code listarCatalogoDeAliados} (CU-138, extendido por CU-140): {@link PublicidadController}
 * esta al limite de largo del barrido.
 *
 * <p>Hasta que L1 las implemente responden 501 con el permiso ya declarado: la sabana de seguridad las recorre con
 * su permiso real (401 sin sesion, 403 sin rol) y nadie recibe un 200 vacio que parezca una respuesta.
 */
abstract class RutasDeLaTienda implements PublicidadApi {

    private SesionDeLaPeticion sesionDeLaTienda;
    private ObjectProvider<CU138ConsultarCatalogoDeAliados> cu138;

    /** Por setter: el constructor de {@link PublicidadController} no cambia (mismo patron que las compras). */
    @Autowired
    void conTienda(SesionDeLaPeticion sesion, ObjectProvider<CU138ConsultarCatalogoDeAliados> cu138) {
        this.sesionDeLaTienda = sesion;
        this.cu138 = cu138;
    }

    /**
     * Tienda de aliados (CORR-C H4): lectura del participante, sin compra.
     *
     * <p>Contrato 1.3.0 (CU-140) agrega filtros, busqueda y orden. Hasta que el lote L1 los implemente, un pedido
     * que use alguno responde 501 en vez de ignorarlos y devolver un catalogo sin filtrar como si estuviera filtrado.
     * Sin filtros nuevos, el comportamiento de 1.1.0 no cambia. La firma (12 parametros) la fija el contrato.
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
            String cursor) {
        boolean usaFiltrosDeLaOla1 = q != null
                || categoria != null
                || socio != null
                || precioMin != null
                || precioMax != null
                || entregaMaxDias != null
                || calificacionMin != null
                || cursor != null
                || (orden != null && !"RECIENTES".equals(orden));
        if (usaFiltrosDeLaOla1) {
            return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
        }
        return ResponseEntity.ok(
                new CatalogoDeAliadosWeb(cu138.getObject()).pagina(limite, fecha, id, sesionDeLaTienda.actual()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ListaDeCategorias> listarCategoriasDeLaTienda() {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PerfilPublicoDeSocio> verPerfilDeSocio(UUID socioId) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    // La firma (10 parametros) la fija la interfaz generada del contrato.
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
            String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }
}
