package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.web.generado.modelo.Carpeta;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaCarpeta;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaEdicionCarpeta;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaMoverACarpeta;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeConversaciones;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-155 · bandeja y carpetas del socio (solo miembros ADMIN o ATENCION).
 *
 * <p>Archivo del lote L1 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>Hasta que el lote las implemente responden 501 con el permiso ya declarado, para que la sabana de
 * seguridad pruebe 401/403 desde hoy.
 */
abstract class RutasDeCarpetas extends RutasDeMensajes {

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeConversaciones> listarBandejaDelSocio(
            UUID socioId, String carpeta, Boolean soloNoLeidas, Integer limite, String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<List<Carpeta>> listarCarpetasDelSocio(UUID socioId) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Carpeta> crearCarpeta(UUID socioId, EntradaCarpeta entradaCarpeta) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Carpeta> editarCarpeta(
            UUID socioId, UUID carpetaId, EntradaEdicionCarpeta entradaEdicionCarpeta) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> borrarCarpeta(UUID socioId, UUID carpetaId) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> moverConversacionACarpeta(
            UUID conversacionId, EntradaMoverACarpeta entradaMoverACarpeta) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }
}
