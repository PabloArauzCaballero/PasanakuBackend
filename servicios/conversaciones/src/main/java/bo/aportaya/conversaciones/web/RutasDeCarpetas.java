package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.chat.CU155Carpetas;
import bo.aportaya.conversaciones.web.chat.MapeoDeChat;
import bo.aportaya.conversaciones.web.generado.modelo.Carpeta;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaCarpeta;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaEdicionCarpeta;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaMoverACarpeta;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeConversaciones;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-155 · bandeja y carpetas del socio (solo miembros ADMIN o ATENCION).
 *
 * <p>Archivo del lote L1 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>Todas exigen PARTICIPANTE y, en el caso de uso, ser miembro ADMIN o ATENCION del socio: lo demas es 404.
 */
abstract class RutasDeCarpetas extends RutasDeMensajes {

    private ObjectProvider<CU155Carpetas> cu155;

    @Autowired
    void conCarpetas(ObjectProvider<CU155Carpetas> cu155) {
        this.cu155 = cu155;
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeConversaciones> listarBandejaDelSocio(
            UUID socioId, String carpeta, Boolean soloNoLeidas, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-155", socioId.toString());
        return ResponseEntity.ok(MapeoDeChat.pagina(cu155.getObject()
                .bandeja(socioId, carpeta, Boolean.TRUE.equals(soloNoLeidas), limite, cursor, sesion().actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<List<Carpeta>> listarCarpetasDelSocio(UUID socioId) {
        Traza.marcarCasoDeUso("CU-155", socioId.toString());
        return ResponseEntity.ok(cu155.getObject().carpetas(socioId, sesion().actual()).stream()
                .map(MapeoDeChat::carpeta)
                .toList());
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Carpeta> crearCarpeta(UUID socioId, EntradaCarpeta entrada) {
        Traza.marcarCasoDeUso("CU-155", socioId.toString());
        var v = cu155.getObject().crear(socioId, entrada.getNombre(), entrada.getOrden(), sesion().actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeChat.carpeta(v));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Carpeta> editarCarpeta(UUID socioId, UUID carpetaId, EntradaEdicionCarpeta entrada) {
        Traza.marcarCasoDeUso("CU-155", carpetaId.toString());
        var v = cu155.getObject()
                .editar(socioId, carpetaId, entrada.getNombre(), entrada.getOrden(), sesion().actual());
        return ResponseEntity.ok(MapeoDeChat.carpeta(v));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Void> borrarCarpeta(UUID socioId, UUID carpetaId) {
        Traza.marcarCasoDeUso("CU-155", carpetaId.toString());
        cu155.getObject().borrar(socioId, carpetaId, sesion().actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Void> moverConversacionACarpeta(UUID conversacionId, EntradaMoverACarpeta entrada) {
        Traza.marcarCasoDeUso("CU-155", conversacionId.toString());
        cu155.getObject().mover(conversacionId, entrada.getCarpetaId(), sesion().actual());
        return ResponseEntity.noContent().build();
    }
}
