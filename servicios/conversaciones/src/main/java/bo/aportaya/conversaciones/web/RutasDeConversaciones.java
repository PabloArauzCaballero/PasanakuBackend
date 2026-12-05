package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.web.generado.ConversacionesApi;
import bo.aportaya.conversaciones.web.generado.modelo.Conversacion;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaIniciarConversacion;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaPreferenciasDeConversacion;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeConversaciones;
import bo.aportaya.conversaciones.web.generado.modelo.PreferenciasDeChat;
import bo.aportaya.conversaciones.web.generado.modelo.PreferenciasDeConversacion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-150 y CU-155 · iniciar, listar y ver conversaciones; bloquear, silenciar y visto.
 *
 * <p>Archivo del lote L1 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>Hasta que el lote las implemente responden 501 con el permiso ya declarado, para que la sabana de
 * seguridad pruebe 401/403 desde hoy.
 */
abstract class RutasDeConversaciones implements ConversacionesApi {

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Conversacion> iniciarConversacion(EntradaIniciarConversacion entradaIniciarConversacion) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeConversaciones> listarMisConversaciones(Integer limite, String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Conversacion> verConversacion(UUID conversacionId) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Conversacion> bloquearConversacion(UUID conversacionId) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Conversacion> desbloquearConversacion(UUID conversacionId) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PreferenciasDeConversacion> cambiarPreferenciasDeConversacion(
            UUID conversacionId, EntradaPreferenciasDeConversacion entradaPreferenciasDeConversacion) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PreferenciasDeChat> verPreferenciasDeChat() {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PreferenciasDeChat> cambiarPreferenciasDeChat(PreferenciasDeChat preferenciasDeChat) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }
}
