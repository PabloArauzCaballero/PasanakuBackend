package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.web.generado.modelo.BoletoDeTiempoReal;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaLectura;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeEventos;
import bo.aportaya.conversaciones.web.generado.modelo.PosicionDeLectura;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-153 · boleto del WebSocket, feed de eventos y lectura (el socket mismo vive en web/tiempo_real, ADR-071).
 *
 * <p>Archivo del lote L2 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeResenasYSugerencias}): el controlador final hereda todas; las dependencias entran por setter.
 *
 * <p>Hasta que el lote las implemente responden 501 con el permiso ya declarado, para que la sabana de
 * seguridad pruebe 401/403 desde hoy.
 */
abstract class RutasDeTiempoReal extends RutasDeModeracion {

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<BoletoDeTiempoReal> emitirBoletoDeTiempoReal() {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeEventos> listarEventosDeConversacion(
            UUID conversacionId, Long desdeVersion, Integer limite) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PosicionDeLectura> marcarLectura(UUID conversacionId, EntradaLectura entradaLectura) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }
}
