package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.chat.CU151IniciarConversacion;
import bo.aportaya.conversaciones.aplicacion.chat.CU156BloqueoYPreferencias;
import bo.aportaya.conversaciones.web.chat.MapeoDeChat;
import bo.aportaya.conversaciones.web.generado.ConversacionesApi;
import bo.aportaya.conversaciones.web.generado.modelo.Conversacion;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaIniciarConversacion;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaPreferenciasDeConversacion;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeConversaciones;
import bo.aportaya.conversaciones.web.generado.modelo.PreferenciasDeChat;
import bo.aportaya.conversaciones.web.generado.modelo.PreferenciasDeConversacion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-151 y CU-156 · iniciar, listar y ver conversaciones; bloquear, silenciar y visto.
 *
 * <p>Archivo del lote L1 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>La identidad sale del token ({@link SesionDeLaPeticion}), nunca del cuerpo; la autorizacion por objeto vive en
 * el caso de uso (404 si la persona no participa).
 */
abstract class RutasDeConversaciones implements ConversacionesApi {

    private SesionDeLaPeticion sesion;
    private ObjectProvider<CU151IniciarConversacion> cu151;
    private ObjectProvider<CU156BloqueoYPreferencias> cu156;

    /** Por setter: el controlador congelado no cambia; {@link ObjectProvider} para los cortes web que no las usan. */
    @Autowired
    void conConversaciones(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU151IniciarConversacion> cu151,
            ObjectProvider<CU156BloqueoYPreferencias> cu156) {
        this.sesion = sesion;
        this.cu151 = cu151;
        this.cu156 = cu156;
    }

    SesionDeLaPeticion sesion() {
        return sesion;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Conversacion> iniciarConversacion(EntradaIniciarConversacion entrada) {
        Traza.marcarCasoDeUso("CU-151", entrada.getSocioId().toString());
        var v = cu151.getObject().iniciar(entrada.getSocioId(), entrada.getPublicacionId(), sesion.actual());
        return ResponseEntity.status(v.creada() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(MapeoDeChat.conversacion(v));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeConversaciones> listarMisConversaciones(Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-151", "mias");
        return ResponseEntity.ok(MapeoDeChat.pagina(cu151.getObject().listarMias(limite, cursor, sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Conversacion> verConversacion(UUID conversacionId) {
        Traza.marcarCasoDeUso("CU-151", conversacionId.toString());
        return ResponseEntity.ok(MapeoDeChat.conversacion(cu151.getObject().ver(conversacionId, sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Conversacion> bloquearConversacion(UUID conversacionId) {
        Traza.marcarCasoDeUso("CU-156", conversacionId.toString());
        return ResponseEntity.ok(MapeoDeChat.conversacion(cu156.getObject().bloquear(conversacionId, sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Conversacion> desbloquearConversacion(UUID conversacionId) {
        Traza.marcarCasoDeUso("CU-156", conversacionId.toString());
        return ResponseEntity.ok(
                MapeoDeChat.conversacion(cu156.getObject().desbloquear(conversacionId, sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<PreferenciasDeConversacion> cambiarPreferenciasDeConversacion(
            UUID conversacionId, EntradaPreferenciasDeConversacion entrada) {
        Traza.marcarCasoDeUso("CU-156", conversacionId.toString());
        var v = cu156.getObject()
                .preferencias(
                        conversacionId,
                        entrada.getSilencio() == null
                                ? null
                                : entrada.getSilencio().getValue(),
                        entrada.getVistoDesactivado(),
                        sesion.actual());
        return ResponseEntity.ok(MapeoDeChat.preferencias(v));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<PreferenciasDeChat> verPreferenciasDeChat() {
        Traza.marcarCasoDeUso("CU-156", "preferencias");
        return ResponseEntity.ok(new PreferenciasDeChat(cu156.getObject().vistoGlobalApagado(sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<PreferenciasDeChat> cambiarPreferenciasDeChat(PreferenciasDeChat preferencias) {
        Traza.marcarCasoDeUso("CU-156", "preferencias");
        return ResponseEntity.ok(new PreferenciasDeChat(
                cu156.getObject().apagarVistoGlobal(preferencias.getVistoDesactivadoGlobal(), sesion.actual())));
    }
}
