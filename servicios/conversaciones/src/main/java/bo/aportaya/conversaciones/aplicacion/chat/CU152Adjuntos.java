package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.aplicacion.chat.Vistas.Contenido;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.UrlDeAdjunto;
import bo.aportaya.conversaciones.aplicacion.chat.Vistas.VistaAdjunto;
import bo.aportaya.conversaciones.dominio.chat.AdjuntoDelChat;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.AdjuntoRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.archivos.TipoPorContenido;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.CupoDeMemoria;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * CU-152 · subir un adjunto (foto, instantanea o audio) y verlo con URL temporal (ADR-034).
 *
 * <p>Orden: (1) en una transaccion corta, la autorizacion por objeto, el bloqueo y un primer control del limite de
 * adjuntos (corta lo secuencial sin tocar MinIO); (2) FUERA de toda transaccion, el tipo por los primeros bytes (nunca la
 * extension ni el Content-Type), los topes de configuracion (C9) y el guardado en MinIO con clave opaca y SHA-256; (3) la
 * fila PENDIENTE, en la MISMA transaccion que vuelve a contar bajo el candado de la persona (R0 H-2: sin eso, 25 subidas
 * concurrentes pasaban las 25 con tope 10). Si el segundo conteo rechaza, el objeto ya subido se da de baja en el almacen
 * y no hay fila. Si MinIO no responde: 503 AP-CU152-07 y no hay fila. Un reintento deja un objeto PENDIENTE huerfano que
 * la retencion da de baja a las 24 h (contrato).
 * El nombre del archivo nunca se guarda ni se registra (regla 90.2.1).
 */
@Service
public class CU152Adjuntos {

    private static final Logger BITACORA = LoggerFactory.getLogger(CU152Adjuntos.class);

    /** Lo que llega de la ruta: cuanto pesa, y como leerlo recien despues de mirar el permiso y el peso (127). */
    public record ArchivoSubido(long bytes, Supplier<byte[]> lectura) {

        /** Uno que ya esta en memoria. */
        public ArchivoSubido(long bytes, byte[] contenido) {
            this(bytes, () -> contenido);
        }

        public <T> T leer(Function<byte[], T> uso) {
            return CupoDeMemoria.DE_SUBIDAS.con(bytes, () -> uso.apply(lectura.get()));
        }
    }

    private final TransaccionDelChat tx;
    private final AccesoPorBase acceso;
    private final AdjuntoRepositorio adjuntos;
    private final MensajeRepositorio mensajes;
    private final RastroDeLecturas rastro;
    private final LimiteDeEnvio limite;
    private final ObjectProvider<AlmacenDeArchivos> almacen;
    private final long imagenMaxBytes;
    private final long audioMaxBytes;
    private final Duration audioMaxDuracion;
    private final Duration vigenciaDeUrl;

    public CU152Adjuntos(
            TransaccionDelChat tx,
            AccesoPorBase acceso,
            AdjuntoRepositorio adjuntos,
            MensajeRepositorio mensajes,
            RastroDeLecturas rastro,
            LimiteDeEnvio limite,
            ObjectProvider<AlmacenDeArchivos> almacen,
            @Value("${aportaya.conversaciones.adjuntos.imagen-max-bytes}") long imagenMaxBytes,
            @Value("${aportaya.conversaciones.adjuntos.audio-max-bytes}") long audioMaxBytes,
            @Value("${aportaya.conversaciones.adjuntos.audio-max-duracion}") Duration audioMaxDuracion,
            @Value("${aportaya.conversaciones.adjuntos.url-temporal}") Duration vigenciaDeUrl) {
        if (imagenMaxBytes > AmbitoArchivo.CHAT.tamanoMaximoPara("image/jpeg")
                || audioMaxBytes > AmbitoArchivo.CHAT.tamanoMaximoPara("audio/ogg")) {
            throw new IllegalStateException("aportaya.conversaciones.adjuntos: un tope supera el del ambito CHAT");
        }
        this.tx = tx;
        this.acceso = acceso;
        this.adjuntos = adjuntos;
        this.mensajes = mensajes;
        this.rastro = rastro;
        this.limite = limite;
        this.almacen = almacen;
        this.imagenMaxBytes = imagenMaxBytes;
        this.audioMaxBytes = audioMaxBytes;
        this.audioMaxDuracion = audioMaxDuracion;
        this.vigenciaDeUrl = vigenciaDeUrl;
    }

    public VistaAdjunto subir(UUID conversacionId, ArchivoSubido archivo, Integer duracionMs, ContextoSesion ctx) {
        UUID actor = ctx.usuarioId();
        tx.ejecutar(ctx, dsl -> {
            var p = acceso.exigir(dsl, actor, conversacionId);
            if (p.conversacion().bloqueada()) {
                throw ErroresDelChat.bloqueada();
            }
            limite.exigirAdjunto(dsl, actor, tx.ahora());
            return p;
        });
        exigirPeso(archivo.bytes(), Math.max(imagenMaxBytes, audioMaxBytes));
        ArchivoGuardado guardado = archivo.leer(contenido -> {
            exigirAdmitido(contenido, archivo.bytes(), duracionMs);
            return guardar(conversacionId, contenido);
        });
        String tipo = guardado.tipoMime();
        Integer duracion = tipo.startsWith("audio/") ? duracionMs : null;
        UUID id = UUID.randomUUID();
        try {
            return tx.ejecutar(ctx, dsl -> {
                limite.exigirAdjunto(dsl, actor, tx.ahora());
                adjuntos.insertar(
                        dsl,
                        id,
                        conversacionId,
                        actor,
                        guardado.clave().toString(),
                        tipo,
                        guardado.bytes(),
                        guardado.hashSha256(),
                        duracion,
                        tx.ahora());
                return new VistaAdjunto(id, tipo, guardado.bytes(), duracion, null, null, "PENDIENTE");
            });
        } catch (ErroresDelChat.LimiteDeEnvio fueraDelTope) {
            darDeBaja(guardado);
            throw fueraDelTope;
        }
    }

    /** Compensacion: el objeto subido que no quedo registrado se da de baja; nunca se sirve porque no tiene fila. */
    private void darDeBaja(ArchivoGuardado guardado) {
        try {
            almacenDisponible().marcarDeBaja(guardado.clave(), "fuera del limite de adjuntos");
        } catch (RuntimeException caida) {
            // Queda como objeto huerfano, igual que un reintento: sin fila nadie lo puede pedir. Sin clave en el log.
            BITACORA.warn("adjunto del chat fuera del limite: el almacen no lo dio de baja");
        }
    }

    /** URL de 5 minutos solo para participantes; la lectura deja rastro (regla 90.2.7). */
    public UrlDeAdjunto ver(UUID conversacionId, UUID adjuntoId, String ip, ContextoSesion ctx) {
        var a = leible(conversacionId, adjuntoId, ip, ctx);
        try {
            String url = almacenDisponible().urlTemporal(ClaveObjeto.de(a.claveObjeto()), vigenciaDeUrl);
            return new UrlDeAdjunto(url, tx.ahora().plus(vigenciaDeUrl));
        } catch (ServicioNoDisponible sinLugar) {
            throw sinLugar;
        } catch (RuntimeException caida) {
            throw ErroresDelChat.almacenNoDisponible();
        }
    }

    /** Los bytes, con el mismo acceso y rastro (ADR-034): el almacen no es publico y su URL no abre en un telefono. */
    public Contenido contenido(UUID conversacionId, UUID adjuntoId, String ip, ContextoSesion ctx) {
        var a = leible(conversacionId, adjuntoId, ip, ctx);
        try {
            var c = almacenDisponible().leer(ClaveObjeto.de(a.claveObjeto()));
            return new Contenido(c.datos(), c.bytes(), a.tipoDetectado());
        } catch (ServicioNoDisponible sinLugar) {
            throw sinLugar;
        } catch (RuntimeException caida) {
            throw ErroresDelChat.almacenNoDisponible();
        }
    }

    private AdjuntoDelChat leible(UUID conversacionId, UUID adjuntoId, String ip, ContextoSesion ctx) {
        UUID actor = ctx.usuarioId();
        return tx.ejecutar(ctx, dsl -> {
            acceso.exigir(dsl, actor, conversacionId);
            var adjunto = adjuntos.ver(dsl, conversacionId, adjuntoId)
                    .filter(x -> !"DE_BAJA".equals(x.estado()))
                    .filter(x -> x.mensajeId() != null || x.subidoPor().equals(actor))
                    .filter(x -> x.mensajeId() == null
                            || mensajes.ver(dsl, conversacionId, x.mensajeId())
                                    .map(m -> m.conContenido())
                                    .orElse(false))
                    .orElseThrow(ErroresDelChat::noEncontrado);
            rastro.registrar(dsl, actor, adjunto.subidoPor(), "verAdjunto " + adjunto.id(), 1, ip, tx.ahora());
            return adjunto;
        });
    }

    private static void exigirPeso(long bytes, long tope) {
        if (bytes <= 0) {
            throw ErroresDelChat.adjuntoNoAdmitido("el archivo esta vacio o incompleto");
        }
        if (bytes > tope) {
            throw ErroresDelChat.adjuntoNoAdmitido("pesa demasiado");
        }
    }

    private void exigirAdmitido(byte[] contenido, long bytes, Integer duracionMs) {
        if (contenido.length != bytes) {
            throw ErroresDelChat.adjuntoNoAdmitido("el archivo esta vacio o incompleto");
        }
        String tipo;
        try {
            tipo = TipoPorContenido.detectar(contenido);
            AmbitoArchivo.CHAT.exigirTipoAdmitido(tipo);
        } catch (ErrorDeDominio e) {
            throw ErroresDelChat.adjuntoNoAdmitido("solo fotos JPEG, PNG o WebP y audios M4A, AAC u Ogg");
        }
        boolean audio = tipo.startsWith("audio/");
        exigirPeso(bytes, audio ? audioMaxBytes : imagenMaxBytes);
        if (audio && duracionMs != null && duracionMs > audioMaxDuracion.toMillis()) {
            throw ErroresDelChat.adjuntoNoAdmitido("el audio dura demasiado");
        }
    }

    private ArchivoGuardado guardar(UUID conversacionId, byte[] contenido) {
        try {
            return almacenDisponible()
                    .guardar(
                            new ContenidoEntrante(new ByteArrayInputStream(contenido), contenido.length, null),
                            AmbitoArchivo.CHAT,
                            new DestinoDeObjeto(conversacionId.toString(), "adjunto"));
        } catch (ErroresDelChat.NoDisponible caida) {
            throw caida;
        } catch (ErrorDeDominio rechazo) {
            // El adaptador S3 envuelve la falla del almacen (conexion, escritura) en un ErrorDeDominio CON causa; sus
            // reglas de tipo y tamano lo lanzan SIN causa. Solo estas ultimas son un archivo no admitido (422): con
            // MinIO caido el contrato dice 503 AP-CU152-07 (H3.S1.M3, descubierto contra MinIO real).
            if (rechazo.getCause() != null) {
                throw ErroresDelChat.almacenNoDisponible();
            }
            throw ErroresDelChat.adjuntoNoAdmitido("el archivo no es valido");
        } catch (RuntimeException caida) {
            throw ErroresDelChat.almacenNoDisponible();
        }
    }

    private AlmacenDeArchivos almacenDisponible() {
        var a = almacen.getIfAvailable();
        if (a == null) {
            throw ErroresDelChat.almacenNoDisponible();
        }
        return a;
    }
}
