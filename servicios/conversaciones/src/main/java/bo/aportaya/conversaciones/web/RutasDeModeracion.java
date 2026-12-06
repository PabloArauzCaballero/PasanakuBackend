package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.web.generado.modelo.Denuncia;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaDenuncia;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaResolucion;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeDenuncias;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-158 · denunciar un mensaje y moderarlo.
 *
 * <p>Archivo del lote L1 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>Hasta que el lote las implemente responden 501 con el permiso ya declarado, para que la sabana de
 * seguridad pruebe 401/403 desde hoy.
 */
abstract class RutasDeModeracion extends RutasDeCarpetas {

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Denuncia> denunciarMensaje(
            UUID conversacionId, UUID mensajeId, EntradaDenuncia entradaDenuncia) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("CONVERSACIONES_MODERAR")
    public ResponseEntity<PaginaDeDenuncias> listarDenunciasDeMensajes(String estado, Integer limite, String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("CONVERSACIONES_MODERAR")
    public ResponseEntity<Denuncia> resolverDenunciaDeMensaje(UUID denunciaId, EntradaResolucion entradaResolucion) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }
}
