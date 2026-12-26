package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos;
import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.chat.CU152EnviarMensaje;
import bo.aportaya.conversaciones.aplicacion.chat.CU154Reaccionar;
import bo.aportaya.conversaciones.aplicacion.chat.CU157BorrarMensaje;
import bo.aportaya.conversaciones.dominio.chat.ContenidoDeMensaje;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.web.chat.MapeoDeChat;
import bo.aportaya.conversaciones.web.generado.modelo.Adjunto;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaBorrado;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaMensaje;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaReaccion;
import bo.aportaya.conversaciones.web.generado.modelo.Mensaje;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeMensajes;
import bo.aportaya.conversaciones.web.generado.modelo.UrlTemporal;
import bo.aportaya.plataforma.dominio.LecturaPorTramos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * CU-152, CU-154 y CU-157 · enviar y listar mensajes, adjuntos, reacciones y borrado.
 *
 * <p>Archivo del lote L1 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>Nunca se registra el contenido de un mensaje ni el nombre de un archivo (regla 90.2.1).
 */
abstract class RutasDeMensajes extends RutasDeConversaciones {

    private ObjectProvider<CU152EnviarMensaje> cu152;
    private ObjectProvider<CU152Adjuntos> adjuntos;
    private ObjectProvider<CU154Reaccionar> cu154;
    private ObjectProvider<CU157BorrarMensaje> cu157;

    @Autowired
    void conMensajes(
            ObjectProvider<CU152EnviarMensaje> cu152,
            ObjectProvider<CU152Adjuntos> adjuntos,
            ObjectProvider<CU154Reaccionar> cu154,
            ObjectProvider<CU157BorrarMensaje> cu157) {
        this.cu152 = cu152;
        this.adjuntos = adjuntos;
        this.cu154 = cu154;
        this.cu157 = cu157;
    }

    /** La IP de quien pide, para el rastro de lectura (regla 90.2.7); nunca se registra en un log. */
    static String ipDeLaPeticion() {
        if (org.springframework.web.context.request.RequestContextHolder.getRequestAttributes()
                instanceof org.springframework.web.context.request.ServletRequestAttributes a) {
            return a.getRequest().getRemoteAddr();
        }
        return "0.0.0.0";
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Mensaje> enviarMensaje(UUID conversacionId, EntradaMensaje e) {
        Traza.marcarCasoDeUso("CU-152", conversacionId.toString());
        var u = e.getUbicacion();
        var aEnviar = new MensajeAEnviar(
                e.getIdCliente(),
                e.getTipo().getValue(),
                e.getTexto(),
                e.getAdjuntoId(),
                u == null ? null : ContenidoDeMensaje.coordenada(u.getLatitud()),
                u == null ? null : ContenidoDeMensaje.coordenada(u.getLongitud()),
                u == null ? null : u.getEtiqueta());
        var v = cu152.getObject().enviarComo(conversacionId, aEnviar, sesion().actual());
        return ResponseEntity.status(v.repetido() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(MapeoDeChat.mensaje(v));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeMensajes> listarMensajes(
            UUID conversacionId, Long antesDeSecuencia, Long despuesDeSecuencia, Integer limite) {
        Traza.marcarCasoDeUso("CU-152", conversacionId.toString());
        return ResponseEntity.ok(MapeoDeChat.pagina(cu152.getObject()
                .listar(conversacionId, antesDeSecuencia, despuesDeSecuencia, limite, sesion().actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Adjunto> subirAdjunto(UUID conversacionId, MultipartFile archivo, Integer duracionMs) {
        Traza.marcarCasoDeUso("CU-152", conversacionId.toString());
        var porLeer = new ArchivoSubido(archivo.getSize(), () -> {
            try {
                return LecturaPorTramos.todo(archivo.getInputStream(), archivo.getSize());
            } catch (java.io.IOException e) {
                throw ErroresDelChat.adjuntoNoAdmitido("no se pudo leer el archivo");
            }
        });
        var v = adjuntos.getObject().subir(conversacionId, porLeer, duracionMs, sesion().actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeChat.adjunto(v));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<UrlTemporal> verAdjunto(UUID conversacionId, UUID adjuntoId) {
        Traza.marcarCasoDeUso("CU-152", conversacionId.toString());
        var u = adjuntos.getObject().ver(conversacionId, adjuntoId, ipDeLaPeticion(), sesion().actual());
        var salida = new UrlTemporal();
        salida.setUrl(u.url());
        salida.setVenceEn(u.venceEn());
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Resource> verContenidoDeAdjunto(UUID conversacionId, UUID adjuntoId) {
        Traza.marcarCasoDeUso("CU-152", conversacionId.toString());
        var c = adjuntos.getObject().contenido(conversacionId, adjuntoId, ipDeLaPeticion(), sesion().actual());
        return MapeoDeChat.binario(c.datos(), c.bytes(), c.tipo());
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Mensaje> reaccionarAMensaje(
            UUID conversacionId, UUID mensajeId, EntradaReaccion entradaReaccion) {
        Traza.marcarCasoDeUso("CU-154", mensajeId.toString());
        var v = cu154.getObject()
                .reaccionar(
                        conversacionId, mensajeId, entradaReaccion.getReaccion().getValue(), sesion().actual());
        return ResponseEntity.ok(MapeoDeChat.mensaje(v));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Void> quitarReaccion(UUID conversacionId, UUID mensajeId) {
        Traza.marcarCasoDeUso("CU-154", mensajeId.toString());
        cu154.getObject().quitar(conversacionId, mensajeId, sesion().actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<Void> borrarMensaje(UUID conversacionId, UUID mensajeId, EntradaBorrado entradaBorrado) {
        Traza.marcarCasoDeUso("CU-157", mensajeId.toString());
        cu157.getObject()
                .borrar(conversacionId, mensajeId, entradaBorrado.getAlcance().getValue(), sesion().actual());
        return ResponseEntity.noContent().build();
    }
}
