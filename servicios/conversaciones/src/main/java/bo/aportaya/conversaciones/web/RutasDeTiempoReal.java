package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.web.generado.modelo.BoletoDeTiempoReal;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaLectura;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeEventos;
import bo.aportaya.conversaciones.web.generado.modelo.PosicionDeLectura;
import bo.aportaya.conversaciones.web.tiempo_real.RutaDelSocket;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-153 · boleto del WebSocket, feed de eventos y lectura (el socket mismo vive en web/tiempo_real, ADR-071).
 *
 * <p>Archivo del lote L2 de la Ola 3 (docs/trabajo/2026-12-05-marketplace-socios/OLA-3/LOTES-OLA-3.md): cada lote
 * implementa solo sus rutas, sin tocar las de otro (regla 70.4.9). Mismo patron de cadena que publicidad
 * ({@code RutasDeComprasAAliados}): el controlador final hereda todas; las dependencias entran por setter con
 * {@link ObjectProvider}, para que el constructor de {@code ConversacionesController} no cambie y los cortes web que
 * no ejercitan estas rutas no tengan que declarar su doble.
 */
abstract class RutasDeTiempoReal extends RutasDeModeracion {

    private SesionDeLaPeticion sesionDeTiempoReal;
    private ObjectProvider<CU153EmitirBoleto> cu153Boleto;

    @Autowired
    void conTiempoReal(SesionDeLaPeticion sesion, ObjectProvider<CU153EmitirBoleto> boleto) {
        this.sesionDeTiempoReal = sesion;
        this.cu153Boleto = boleto;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<BoletoDeTiempoReal> emitirBoletoDeTiempoReal() {
        Traza.marcarCasoDeUso("CU-153", "boleto");
        var emitido = cu153Boleto.getObject().emitir(sesionDeTiempoReal.actual(), sesionDeTiempoReal.idDeLaSesion());
        var salida = new BoletoDeTiempoReal(
                emitido.boleto(),
                emitido.venceEn(),
                BoletoDeTiempoReal.RutaEnum.fromValue(RutaDelSocket.RUTA_PUBLICA),
                BoletoDeTiempoReal.SubprotocoloEnum.fromValue(RutaDelSocket.SUBPROTOCOLO));
        return ResponseEntity.status(HttpStatus.CREATED).body(salida);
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
