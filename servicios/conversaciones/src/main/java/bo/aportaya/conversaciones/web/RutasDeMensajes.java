package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.web.generado.modelo.Adjunto;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaBorrado;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaMensaje;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaReaccion;
import bo.aportaya.conversaciones.web.generado.modelo.Mensaje;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeMensajes;
import bo.aportaya.conversaciones.web.generado.modelo.UrlTemporal;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * CU-151, CU-153 y CU-156 · enviar y listar mensajes, adjuntos, reacciones y borrado.
 *
 * <p>Archivo del lote L1 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>Hasta que el lote las implemente responden 501 con el permiso ya declarado, para que la sabana de
 * seguridad pruebe 401/403 desde hoy.
 */
abstract class RutasDeMensajes extends RutasDeConversaciones {

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Mensaje> enviarMensaje(UUID conversacionId, EntradaMensaje entradaMensaje) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeMensajes> listarMensajes(
            UUID conversacionId, Long antesDeSecuencia, Long despuesDeSecuencia, Integer limite) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Adjunto> subirAdjunto(UUID conversacionId, MultipartFile archivo, Integer duracionMs) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<UrlTemporal> verAdjunto(UUID conversacionId, UUID adjuntoId) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Mensaje> reaccionarAMensaje(
            UUID conversacionId, UUID mensajeId, EntradaReaccion entradaReaccion) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> quitarReaccion(UUID conversacionId, UUID mensajeId) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> borrarMensaje(UUID conversacionId, UUID mensajeId, EntradaBorrado entradaBorrado) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }
}
