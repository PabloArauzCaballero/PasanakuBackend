package bo.aportaya.conversaciones.web.chat;

import bo.aportaya.conversaciones.aplicacion.chat.Vistas;
import bo.aportaya.conversaciones.web.generado.modelo.Adjunto;
import bo.aportaya.conversaciones.web.generado.modelo.Carpeta;
import bo.aportaya.conversaciones.web.generado.modelo.ConteoDeReaccion;
import bo.aportaya.conversaciones.web.generado.modelo.Conversacion;
import bo.aportaya.conversaciones.web.generado.modelo.Denuncia;
import bo.aportaya.conversaciones.web.generado.modelo.DenunciaParaModerar;
import bo.aportaya.conversaciones.web.generado.modelo.Lado;
import bo.aportaya.conversaciones.web.generado.modelo.Mensaje;
import bo.aportaya.conversaciones.web.generado.modelo.MotivoDenuncia;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeConversaciones;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeDenuncias;
import bo.aportaya.conversaciones.web.generado.modelo.PaginaDeMensajes;
import bo.aportaya.conversaciones.web.generado.modelo.PreferenciasDeConversacion;
import bo.aportaya.conversaciones.web.generado.modelo.Reaccion;
import bo.aportaya.conversaciones.web.generado.modelo.Silencio;
import bo.aportaya.conversaciones.web.generado.modelo.TipoMensaje;
import bo.aportaya.conversaciones.web.generado.modelo.Ubicacion;
import java.io.InputStream;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Traduce las vistas del chat al contrato 0.1.0. No decide nada: lo que no viaja (contenido de un borrado, carpeta
 * hacia el cliente, idCliente ajeno) ya lo resolvio la aplicacion. Las coordenadas viajan como cadena exacta (C10).
 */
public final class MapeoDeChat {

    private MapeoDeChat() {}

    public static Conversacion conversacion(Vistas.VistaConversacion v) {
        var c = new Conversacion();
        c.setConversacionId(v.conversacionId());
        c.setSocioId(v.socioId());
        c.setNombreSocio(v.nombreSocio());
        c.setLogoSocioUrl(v.logoSocioUrl());
        c.setNombreCliente(v.nombreCliente());
        c.setPublicacionOrigenId(v.publicacionOrigenId());
        c.setMiLado(Lado.fromValue(v.miLado().name()));
        c.setEstado(Conversacion.EstadoEnum.fromValue(v.estado()));
        c.setBloqueadaPorMi(v.bloqueadaPorMi());
        c.setBloqueadaPorElOtroLado(v.bloqueadaPorElOtroLado());
        c.setSilencio(preferencias(v.silencio()));
        c.setCarpetaId(v.carpetaId());
        c.setUltimaSecuencia(v.ultimaSecuencia());
        c.setUltimaVersion(v.ultimaVersion());
        c.setNoLeidos(v.noLeidos());
        c.setUltimoMensaje(v.ultimoMensaje() == null ? null : mensaje(v.ultimoMensaje()));
        c.setUltimoMensajeEn(v.ultimoMensajeEn());
        c.setCreadaEn(v.creadaEn());
        return c;
    }

    public static PaginaDeConversaciones pagina(Vistas.PaginaDeConversaciones p) {
        var salida = new PaginaDeConversaciones();
        salida.setElementos(
                p.elementos().stream().map(MapeoDeChat::conversacion).toList());
        salida.setProximoCursor(p.proximoCursor());
        return salida;
    }

    public static PreferenciasDeConversacion preferencias(Vistas.VistaPreferencias v) {
        var p = new PreferenciasDeConversacion();
        p.setSilencio(Silencio.fromValue(v.silencio().name()));
        p.setSilenciadaHasta(v.silenciadaHasta());
        p.setVistoDesactivado(v.vistoDesactivado());
        return p;
    }

    public static Mensaje mensaje(Vistas.VistaMensaje v) {
        var m = new Mensaje();
        m.setMensajeId(v.mensajeId());
        m.setConversacionId(v.conversacionId());
        m.setSecuencia(v.secuencia());
        m.setVersion(v.version());
        m.setIdCliente(v.idCliente());
        m.setLado(Lado.fromValue(v.lado().name()));
        m.setEsMio(v.esMio());
        m.setTipo(TipoMensaje.fromValue(v.tipo()));
        m.setTexto(v.texto());
        m.setAdjunto(v.adjunto() == null ? null : adjunto(v.adjunto()));
        if (v.latitud() != null && v.longitud() != null) {
            var u = new Ubicacion(v.latitud().toPlainString(), v.longitud().toPlainString());
            u.setEtiqueta(v.etiquetaUbicacion());
            m.setUbicacion(u);
        }
        m.setEstado(Mensaje.EstadoEnum.fromValue(v.estado()));
        m.setEntregado(v.entregado());
        m.setVisto(v.visto());
        m.setReacciones(v.reacciones().stream()
                .map(r -> new ConteoDeReaccion(Reaccion.fromValue(r.reaccion()), r.cantidad(), r.mia()))
                .toList());
        m.setEnviadoEn(v.enviadoEn());
        return m;
    }

    public static PaginaDeMensajes pagina(Vistas.PaginaDeMensajes p) {
        var salida = new PaginaDeMensajes();
        salida.setElementos(p.elementos().stream().map(MapeoDeChat::mensaje).toList());
        salida.setHayAnteriores(p.hayAnteriores());
        salida.setHayPosteriores(p.hayPosteriores());
        return salida;
    }

    public static Adjunto adjunto(Vistas.VistaAdjunto v) {
        var a = new Adjunto();
        a.setAdjuntoId(v.adjuntoId());
        a.setTipoDetectado(Adjunto.TipoDetectadoEnum.fromValue(v.tipoDetectado()));
        a.setBytes(v.bytes());
        a.setDuracionMs(v.duracionMs());
        a.setAncho(v.ancho());
        a.setAlto(v.alto());
        a.setEstado(Adjunto.EstadoEnum.fromValue(v.estado()));
        return a;
    }

    public static Carpeta carpeta(Vistas.VistaCarpeta v) {
        var c = new Carpeta();
        c.setCarpetaId(v.carpetaId());
        c.setNombre(v.nombre());
        c.setOrden(v.orden());
        c.setNoLeidas(v.noLeidas());
        return c;
    }

    public static Denuncia denuncia(Vistas.VistaDenuncia v) {
        var d = new Denuncia();
        d.setDenunciaId(v.denunciaId());
        d.setMensajeId(v.mensajeId());
        d.setMotivo(MotivoDenuncia.fromValue(v.motivo()));
        d.setEstado(Denuncia.EstadoEnum.fromValue(v.estado()));
        d.setCreadaEn(v.creadaEn());
        d.setResueltaEn(v.resueltaEn());
        return d;
    }

    public static PaginaDeDenuncias pagina(Vistas.PaginaDeDenuncias p) {
        var salida = new PaginaDeDenuncias();
        salida.setElementos(p.elementos().stream()
                .map(e -> {
                    var d = new DenunciaParaModerar();
                    d.setDenuncia(denuncia(e.denuncia()));
                    d.setDetalle(e.detalle());
                    d.setMensaje(mensaje(e.mensaje()));
                    d.setContexto(
                            e.contexto().stream().map(MapeoDeChat::mensaje).toList());
                    return d;
                })
                .toList());
        salida.setProximoCursor(p.proximoCursor());
        return salida;
    }

    /** Sin cache en ningun lado y sin que el navegador adivine otro tipo ni ejecute nada: es un archivo de una persona. */
    public static ResponseEntity<Resource> binario(InputStream datos, long bytes, String tipo) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(tipo))
                .contentLength(bytes)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(new InputStreamResource(datos));
    }
}
