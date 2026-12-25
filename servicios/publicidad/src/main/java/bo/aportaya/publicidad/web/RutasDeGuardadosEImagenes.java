package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU169Guardados;
import bo.aportaya.publicidad.aplicacion.ImagenesDeLaTienda;
import bo.aportaya.publicidad.socios.aplicacion.CU168Sucursales;
import bo.aportaya.publicidad.socios.web.MapeoDeSucursales;
import bo.aportaya.publicidad.socios.web.RespuestaDeImagen;
import bo.aportaya.publicidad.web.generado.PublicidadApi;
import bo.aportaya.publicidad.web.generado.modelo.Guardado;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeSucursales;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeGuardados;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;

/**
 * Lo que sumo el contrato 4.0.0 a la tienda: guardados (CU-169), sucursales de un negocio (CU-168) y los bytes de las
 * imagenes (CU-147). Mismo patron que {@link RutasDeLaTienda}: dependencias por setter, traduce y delega.
 */
abstract class RutasDeGuardadosEImagenes implements PublicidadApi {

    private SesionDeLaPeticion sesionDeGuardados;
    private ObjectProvider<CU169Guardados> cu169;
    private ObjectProvider<CU168Sucursales> cu168;
    private ObjectProvider<ImagenesDeLaTienda> imagenes;

    @Autowired
    void conGuardados(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU169Guardados> cu169,
            ObjectProvider<CU168Sucursales> cu168,
            ObjectProvider<ImagenesDeLaTienda> imagenes) {
        this.sesionDeGuardados = sesion;
        this.cu169 = cu169;
        this.cu168 = cu168;
        this.imagenes = imagenes;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> guardarPublicacion(UUID publicacionId) {
        Traza.marcarCasoDeUso("CU-169", publicacionId.toString());
        cu169.getObject().guardar(publicacionId, sesionDeGuardados.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> quitarGuardado(UUID publicacionId) {
        Traza.marcarCasoDeUso("CU-169", publicacionId.toString());
        cu169.getObject().quitar(publicacionId, sesionDeGuardados.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeGuardados> listarGuardados(Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-169", "listar");
        var p = cu169.getObject().listar(limite, cursor, sesionDeGuardados.actual());
        var salida = new PaginaDeGuardados(p.items().stream()
                .map(g ->
                        new Guardado(CatalogoDeAliadosWeb.publicacion(g.publicacion()), g.disponible(), g.guardadoEn()))
                .toList());
        salida.setProximoCursor(p.proximoCursor().orElse(null));
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ListaDeSucursales> listarSucursalesDeSocio(UUID socioId) {
        Traza.marcarCasoDeUso("CU-168", socioId.toString());
        return ResponseEntity.of(
                cu168.getObject().publicas(socioId, sesionDeGuardados.actual()).map(MapeoDeSucursales::lista));
    }

    @Override
    @Publico("CU-147: un visor de imagenes no manda token; solo sirve piezas aprobadas que la tienda ya muestra")
    public ResponseEntity<Resource> verImagenDeLaTienda(UUID piezaId, String v) {
        return RespuestaDeImagen.publica(imagenes.getObject().publica(piezaId));
    }

    @Override
    @Permiso("PUBLICIDAD_MODERAR")
    public ResponseEntity<Resource> verContenidoDePieza(UUID piezaId) {
        Traza.marcarCasoDeUso("CU-112", piezaId.toString());
        return RespuestaDeImagen.privada(imagenes.getObject().deModeracion(piezaId, sesionDeGuardados.actual()));
    }
}
