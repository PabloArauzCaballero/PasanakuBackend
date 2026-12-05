package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.FeedRepositorio.Cabecera;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.FeedRepositorio.Fila;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.FeedRepositorio.Mensaje;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Un evento del feed visto por una persona: {@code esMio} e {@code idCliente} dependen de quien mira, y fuera de
 * {@code VISIBLE}/{@code EN_REVISION} el mensaje viaja sin contenido (contrato {@code Mensaje}).
 *
 * <p>Brecha registrada (REPORTE L2): {@code adjunto}, {@code reacciones}, {@code entregado}/{@code visto} por mensaje y
 * el «borrado para mi» los arma la lectura de L1 ({@code listarMensajes}); el evento lleva el mensaje base y el
 * cliente pide el detalle por REST si lo necesita.
 */
final class VistaDelEvento {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() {};

    private VistaDelEvento() {}

    static EventoEnVivo para(UUID conversacionId, Fila fila, Cabecera cabecera, UUID espectador, Lado lado) {
        Map<String, Object> mensaje = fila.mensaje() == null ? null : mensaje(conversacionId, fila, espectador);
        var evento = new EventoEnVivo(
                conversacionId,
                fila.version(),
                fila.tipo(),
                fila.mensajeId(),
                mensaje,
                datos(fila.datosJson()),
                fila.ocurridoEn(),
                cabecera.clienteId(),
                cabecera.socioId());
        return new EventoEnVivo(
                evento.conversacionId(),
                evento.version(),
                evento.tipoEvento(),
                evento.mensajeId(),
                evento.mensaje(),
                evento.datosPara(lado == Lado.SOCIO),
                evento.ocurridoEn(),
                evento.clienteId(),
                evento.socioId());
    }

    private static Map<String, Object> mensaje(UUID conversacionId, Fila fila, UUID espectador) {
        Mensaje m = fila.mensaje();
        boolean esMio = m.autorId().equals(espectador);
        String estado = estado(m);
        Map<String, Object> salida = new LinkedHashMap<>();
        salida.put("mensajeId", m.id());
        salida.put("conversacionId", conversacionId);
        salida.put("secuencia", m.secuencia());
        salida.put("version", fila.version());
        if (esMio) {
            salida.put("idCliente", m.idCliente());
        }
        salida.put("lado", m.lado());
        salida.put("esMio", esMio);
        salida.put("tipo", m.tipo());
        if ("VISIBLE".equals(estado) || "EN_REVISION".equals(estado)) {
            if (m.texto() != null) {
                salida.put("texto", m.texto());
            }
            if (m.latitud() != null) {
                Map<String, Object> ubicacion = new LinkedHashMap<>();
                ubicacion.put("latitud", m.latitud().toPlainString());
                ubicacion.put("longitud", m.longitud().toPlainString());
                if (m.etiquetaUbicacion() != null) {
                    ubicacion.put("etiqueta", m.etiquetaUbicacion());
                }
                salida.put("ubicacion", ubicacion);
            }
        }
        salida.put("estado", estado);
        salida.put("reacciones", List.of());
        salida.put("enviadoEn", m.enviadoEn());
        return salida;
    }

    private static String estado(Mensaje m) {
        if (m.purgado()) {
            return "PURGADO";
        }
        if (m.borradoParaTodos()) {
            return "BORRADO_PARA_TODOS";
        }
        return m.estadoModeracion();
    }

    private static Map<String, Object> datos(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> leido = JSON.readValue(json, MAPA);
            return leido == null ? Map.of() : leido;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalStateException("evento_conversacion.datos no es JSON", ilegible);
        }
    }
}
