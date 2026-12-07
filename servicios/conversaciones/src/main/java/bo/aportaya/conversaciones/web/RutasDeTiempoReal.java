package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153ListarEventos;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153MarcarLectura;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.ConversacionNoVisible;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.EventoEnVivo;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.FueraDelFeed;
import bo.aportaya.conversaciones.web.generado.modelo.BoletoDeTiempoReal;
import bo.aportaya.conversaciones.web.generado.modelo.EntradaLectura;
import bo.aportaya.conversaciones.web.generado.modelo.EventoDeConversacion;
import bo.aportaya.conversaciones.web.generado.modelo.Mensaje;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeEventos;
import bo.aportaya.conversaciones.web.generado.modelo.PosicionDeLectura;
import bo.aportaya.conversaciones.web.generado.modelo.TipoEvento;
import bo.aportaya.conversaciones.web.tiempo_real.RutaDelSocket;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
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

    private static final ObjectMapper MENSAJES =
            JsonMapper.builder().addModule(new JavaTimeModule()).build();

    private SesionDeLaPeticion sesionDeTiempoReal;
    private ObjectProvider<CU153EmitirBoleto> cu153Boleto;
    private ObjectProvider<CU153ListarEventos> cu153Feed;
    private ObjectProvider<CU153MarcarLectura> cu153Lectura;

    @Autowired
    void conTiempoReal(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU153EmitirBoleto> boleto,
            ObjectProvider<CU153ListarEventos> feed,
            ObjectProvider<CU153MarcarLectura> lectura) {
        this.sesionDeTiempoReal = sesion;
        this.cu153Boleto = boleto;
        this.cu153Feed = feed;
        this.cu153Lectura = lectura;
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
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

    // `limite` nunca llega nulo: el contrato fija default 200 y 1..500 (lo aplica la interfaz generada).
    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    @SuppressWarnings({"unchecked", "rawtypes"})
    public ResponseEntity<PaginaDeEventos> listarEventosDeConversacion(
            UUID conversacionId, Long desdeVersion, Integer limite) {
        Traza.marcarCasoDeUso("CU-153", conversacionId.toString());
        try {
            var pagina =
                    cu153Feed.getObject().listar(sesionDeTiempoReal.actual(), conversacionId, desdeVersion, limite);
            var salida = new PaginaDeEventos(
                    pagina.eventos().stream().map(RutasDeTiempoReal::evento).toList(), pagina.ultimaVersion());
            return ResponseEntity.ok(salida);
        } catch (ConversacionNoVisible noVisible) {
            return ResponseEntity.notFound().build();
        } catch (FueraDelFeed fuera) {
            // El tipo de la respuesta es el de la operacion; el 409 lleva el Error del contrato.
            return (ResponseEntity) ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ErrorApi.de(FueraDelFeed.CODIGO, fuera.getMessage(), Traza.actual()));
        }
    }

    static EventoDeConversacion evento(EventoEnVivo e) {
        var salida = new EventoDeConversacion(
                e.conversacionId(), e.version(), TipoEvento.fromValue(e.tipoEvento()), e.ocurridoEn());
        salida.setMensajeId(e.mensajeId());
        salida.setDatos(e.datos());
        if (e.mensaje() != null) {
            salida.setMensaje(MENSAJES.convertValue(e.mensaje(), Mensaje.class));
        }
        return salida;
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("PORTAL_SOCIO")
    public ResponseEntity<PosicionDeLectura> marcarLectura(UUID conversacionId, EntradaLectura entradaLectura) {
        Traza.marcarCasoDeUso("CU-153", conversacionId.toString());
        try {
            var posicion = cu153Lectura
                    .getObject()
                    .marcar(sesionDeTiempoReal.actual(), conversacionId, entradaLectura.getHastaSecuencia());
            // ENTREGADO/VISTO salen por el outbox (evento_publicado): cada replica los entrega a sus sockets.
            return ResponseEntity.ok(new PosicionDeLectura(
                    posicion.conversacionId(), posicion.ultimaSecuenciaEntregada(), posicion.ultimaSecuenciaLeida()));
        } catch (ConversacionNoVisible noVisible) {
            return ResponseEntity.notFound().build();
        }
    }
}
