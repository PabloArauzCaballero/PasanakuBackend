package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.publicidad.web.generado.PublicidadApi;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeCategorias;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.PerfilPublicoDeSocio;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-140 · las rutas nuevas de la tienda (MKT Ola 1, contrato 1.3.0): categorias, perfil publico del socio y su
 * catalogo. Aparte de {@link PublicidadController} para que el lote L1 las implemente sin tocar el archivo de otro
 * lote (lotes disjuntos en archivos, regla 70.4.9). Mismo patron que {@link RutasDeComprasAAliados}: las
 * dependencias entran por setter, el constructor del controlador no cambia.
 *
 * <p>Hasta que L1 las implemente responden 501 con el permiso ya declarado: la sabana de seguridad las recorre con
 * su permiso real (401 sin sesion, 403 sin rol) y nadie recibe un 200 vacio que parezca una respuesta.
 */
abstract class RutasDeLaTienda implements PublicidadApi {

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
