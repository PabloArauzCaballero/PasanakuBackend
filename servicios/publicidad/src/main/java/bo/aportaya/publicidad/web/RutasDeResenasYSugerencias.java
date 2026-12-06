package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDenuncia;
import bo.aportaya.publicidad.web.generado.modelo.EntradaResena;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRespuestaResena;
import bo.aportaya.publicidad.web.generado.modelo.EntradaSugerencia;
import bo.aportaya.publicidad.web.generado.modelo.EntradaSugerenciasLeidas;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeMisCompras;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeResenas;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeSugerencias;
import bo.aportaya.publicidad.web.generado.modelo.ResenaPublica;
import bo.aportaya.publicidad.web.generado.modelo.SalidaDenuncia;
import bo.aportaya.publicidad.web.generado.modelo.SalidaSugerencia;
import bo.aportaya.publicidad.web.generado.modelo.SalidaSugerenciasLeidas;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-141 y CU-142 · resenas de compradores verificados, sugerencias al socio y «Mis compras» (MKT Ola 1, contrato
 * 1.3.0; 1.4.0 suma {@code marcarSugerenciasLeidas}). Aparte de {@link PublicidadController} para que el lote L2 las implemente sin tocar el archivo de otro
 * lote (regla 70.4.9). Mismo patron que {@link RutasDeComprasAAliados}: dependencias por setter.
 *
 * <p>Hasta que L2 las implemente responden 501 con el permiso ya declarado. La sabana de seguridad necesita el
 * permiso de cada operacion con {@code Idempotency-Key} para probar que sin la clave no hay efecto: sin
 * {@code @Permiso} la sabana no tiene con que armar la sesion.
 */
abstract class RutasDeResenasYSugerencias extends RutasDeLaTienda {

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeMisCompras> listarMisCompras(Integer limite, String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ResenaPublica> calificarCompra(UUID compraId, UUID idempotencyKey, EntradaResena cuerpo) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeResenas> listarResenasDePublicacion(
            UUID publicacionId, Integer limite, String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeResenas> listarResenasDeSocio(UUID socioId, Integer limite, String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ResenaPublica> responderResena(
            UUID resenaId, UUID idempotencyKey, EntradaRespuestaResena cuerpo) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaDenuncia> denunciarResena(UUID resenaId, UUID idempotencyKey, EntradaDenuncia cuerpo) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaSugerencia> sugerirAlSocio(
            UUID socioId, UUID idempotencyKey, EntradaSugerencia cuerpo) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeSugerencias> listarSugerenciasDelSocio(UUID socioId, Integer limite, String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    /** 1.4.0 (R0 #613, hallazgo 9): marcar como leidas sale del GET a un POST idempotente por estado. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaSugerenciasLeidas> marcarSugerenciasLeidas(
            UUID socioId, EntradaSugerenciasLeidas cuerpo) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeSugerencias> listarMisSugerencias(Integer limite, String cursor) {
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();
    }
}
