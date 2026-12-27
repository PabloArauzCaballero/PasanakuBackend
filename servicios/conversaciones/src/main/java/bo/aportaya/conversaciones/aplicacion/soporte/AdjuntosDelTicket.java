package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.CU152Adjuntos.ArchivoSubido;
import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.FotoDelTicket;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaAdjunto;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.infraestructura.chat.RastroDeLecturas;
import bo.aportaya.conversaciones.infraestructura.soporte.HiloDelTicketRepositorio;
import bo.aportaya.plataforma.archivos.AlmacenDeArchivos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.archivos.TipoPorContenido;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Las fotos de un ticket, por el mismo camino que las del chat (CU-152, ADR-034): autorizacion en una transaccion
 * corta, almacen FUERA de toda transaccion, y la fila PENDIENTE al final, contada de nuevo bajo candado. Solo imagenes.
 * El nombre del archivo no se guarda ni se registra.
 */
@Service
public class AdjuntosDelTicket {

    private static final Logger BITACORA = LoggerFactory.getLogger(AdjuntosDelTicket.class);

    private final TransaccionDelChat tx;
    private final CU160Conversar conversar;
    private final HiloDelTicketRepositorio hilo;
    private final LimitesDeSoporte limites;
    private final RastroDeLecturas rastro;
    private final ObjectProvider<AlmacenDeArchivos> almacen;
    private final long imagenMaxBytes;

    public AdjuntosDelTicket(
            TransaccionDelChat tx,
            CU160Conversar conversar,
            HiloDelTicketRepositorio hilo,
            LimitesDeSoporte limites,
            RastroDeLecturas rastro,
            ObjectProvider<AlmacenDeArchivos> almacen,
            @Value("${aportaya.conversaciones.adjuntos.imagen-max-bytes}") long imagenMaxBytes) {
        this.tx = tx;
        this.conversar = conversar;
        this.hilo = hilo;
        this.limites = limites;
        this.rastro = rastro;
        this.almacen = almacen;
        this.imagenMaxBytes = imagenMaxBytes;
    }

    public VistaAdjunto subir(UUID ticketId, Lado lado, ArchivoSubido archivo, ContextoSesion ctx) {
        UUID autor = ctx.usuarioId();
        tx.ejecutar(ctx, dsl -> {
            CU160Conversar.exigirQuePuedaEscribir(conversar.exigir(dsl, ticketId, lado, autor, false), lado, autor);
            limites.exigirAdjunto(dsl, autor, tx.ahora());
            return null;
        });
        exigirPeso(archivo.bytes());
        ArchivoGuardado guardado = archivo.leer(contenido -> {
            exigirFoto(contenido, archivo.bytes());
            return guardar(ticketId, contenido);
        });
        try {
            return tx.ejecutar(ctx, dsl -> {
                // Primero el ticket y despues el autor, igual que al escribir: al reves, una foto y un texto a la vez
                // se bloquean entre si. De paso se vuelve a mirar que siga abierto.
                CU160Conversar.exigirQuePuedaEscribir(conversar.exigir(dsl, ticketId, lado, autor, true), lado, autor);
                limites.exigirAdjunto(dsl, autor, tx.ahora());
                return ArmadoDeTickets.adjunto(hilo.guardarAdjunto(
                        dsl,
                        ticketId,
                        autor,
                        guardado.clave().toString(),
                        guardado.tipoMime(),
                        guardado.bytes(),
                        guardado.hashSha256(),
                        tx.ahora()));
            });
        } catch (RuntimeException noQuedo) {
            compensar(guardado);
            throw noQuedo;
        }
    }

    /**
     * Los bytes, servidos por este servicio (ADR-034, igual que las fotos del expediente en kyc): el almacen no es
     * publico y un enlace prefirmado contra el no abre en un telefono. El permiso se mira en cada pedido.
     */
    public FotoDelTicket ver(UUID ticketId, UUID adjuntoId, Lado lado, String ip, ContextoSesion ctx) {
        var a = tx.ejecutar(ctx, dsl -> {
            conversar.exigir(dsl, ticketId, lado, ctx.usuarioId(), false);
            var adjunto =
                    hilo.visible(dsl, ticketId, adjuntoId, ctx.usuarioId()).orElseThrow(ErroresDeSoporte::noEncontrado);
            rastro.registrar(
                    dsl, ctx.usuarioId(), adjunto.getSubidoPor(), "adjunto de ticket " + adjuntoId, 1, ip, tx.ahora());
            return adjunto;
        });
        try {
            var contenido = disponible().leer(ClaveObjeto.de(a.getClaveObjeto()));
            return new FotoDelTicket(contenido.datos(), contenido.bytes(), a.getTipoDetectado());
        } catch (ServicioNoDisponible sinLugar) {
            throw sinLugar;
        } catch (RuntimeException caida) {
            throw ErroresDeSoporte.almacenNoDisponible();
        }
    }

    /** El objeto subido que no quedo registrado se da de baja; sin fila, nadie lo puede pedir. */
    private void compensar(ArchivoGuardado guardado) {
        try {
            disponible().marcarDeBaja(guardado.clave(), "adjunto de soporte sin registrar");
        } catch (RuntimeException caida) {
            BITACORA.warn("adjunto de soporte sin registrar: el almacen no lo dio de baja");
        }
    }

    private void exigirPeso(long bytes) {
        if (bytes <= 0) {
            throw ErroresDeSoporte.adjuntoNoAdmitido("el archivo esta vacio o incompleto");
        }
        if (bytes > imagenMaxBytes) {
            throw ErroresDeSoporte.adjuntoNoAdmitido("pesa demasiado");
        }
    }

    private static void exigirFoto(byte[] contenido, long bytes) {
        if (contenido.length != bytes) {
            throw ErroresDeSoporte.adjuntoNoAdmitido("el archivo esta vacio o incompleto");
        }
        String tipo;
        try {
            tipo = TipoPorContenido.detectar(
                    Arrays.copyOf(contenido, Math.min(contenido.length, TipoPorContenido.BYTES_A_MIRAR)));
            AmbitoArchivo.CHAT.exigirTipoAdmitido(tipo);
        } catch (ErrorDeDominio desconocido) {
            throw ErroresDeSoporte.adjuntoNoAdmitido("solo fotos JPEG, PNG o WebP");
        }
        if (!tipo.startsWith("image/")) {
            throw ErroresDeSoporte.adjuntoNoAdmitido("solo fotos JPEG, PNG o WebP");
        }
    }

    private ArchivoGuardado guardar(UUID ticketId, byte[] contenido) {
        try {
            return disponible()
                    .guardar(
                            new ContenidoEntrante(new ByteArrayInputStream(contenido), contenido.length, null),
                            AmbitoArchivo.CHAT,
                            new DestinoDeObjeto(ticketId.toString(), "adjunto"));
        } catch (ErrorDeNegocio propio) {
            throw propio;
        } catch (ErrorDeDominio rechazo) {
            // Con causa es una falla del almacen; sin causa, una regla de tipo o tamano (igual que CU152Adjuntos).
            throw rechazo.getCause() != null
                    ? ErroresDeSoporte.almacenNoDisponible()
                    : ErroresDeSoporte.adjuntoNoAdmitido("el archivo no es valido");
        } catch (RuntimeException caida) {
            throw ErroresDeSoporte.almacenNoDisponible();
        }
    }

    private AlmacenDeArchivos disponible() {
        var a = almacen.getIfAvailable();
        if (a == null) {
            throw ErroresDeSoporte.almacenNoDisponible();
        }
        return a;
    }
}
