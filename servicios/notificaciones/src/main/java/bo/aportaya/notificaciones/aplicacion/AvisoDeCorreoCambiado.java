package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CifradoDeContacto;
import bo.aportaya.plataforma.dominio.CifradoDeContacto.Cifrado;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-09 §6 · el correo de una cuenta cambio (evento {@code identidad.aviso_de_correo_cambiado}). Siempre queda en la app;
 * y si antes habia un correo confirmado se le escribe a ESE, por la cola de envios y sus reintentos. La casilla llega
 * cifrada: cuando esto se consume el canal vigente ya puede ser la nueva.
 */
@Service
public class AvisoDeCorreoCambiado {

    public static final String TIPO_DEL_EVENTO = "identidad.aviso_de_correo_cambiado";
    static final String EVENTO_NOTIFICABLE = "CORREO_DE_LA_CUENTA_CAMBIADO";
    static final String CONSUMIDOR = "notificaciones.aviso_de_correo_cambiado";
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000808");

    public enum Resultado {
        DESPACHADO,
        DUPLICADO
    }

    /** La carga v1. {@code anterior} vacio: no habia un correo confirmado a quien escribirle. */
    public record Cambio(UUID usuarioId, Optional<Cifrado> anterior, UUID correlacion) {
        public Cambio {
            Objects.requireNonNull(usuarioId, "usuarioId");
            Objects.requireNonNull(anterior, "anterior");
            Objects.requireNonNull(correlacion, "correlacion");
        }
    }

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion despacho;
    private final Consumidos consumidos = new Consumidos("notificaciones");
    private final CifradoDeContacto cifrado;

    public AvisoDeCorreoCambiado(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion despacho,
            @Value("${aportaya.contacto.llaves:}") String llaves,
            @Value("${aportaya.contacto.version-vigente:}") String vigente) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.despacho = despacho;
        this.cifrado = new CifradoDeContacto(llaves, vigente);
    }

    @Transactional
    public Resultado registrar(UUID eventoId, Cambio cambio) {
        UUID usuario = cambio.usuarioId();
        ContextoSesion ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(cambio.correlacion().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            UUID evento = notificaciones
                    .eventoPorTipo(dsl, EVENTO_NOTIFICABLE)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(80, 1), "El evento " + EVENTO_NOTIFICABLE + " no esta en el catalogo."));
            String hecho = eventoId + ":" + usuario + ":";
            despacho.despacharEn(dsl, entrada(evento, usuario, "IN_APP", hecho), ctx);
            cambio.anterior()
                    .ifPresent(sobre -> despacho.despacharACasillaEn(
                            dsl,
                            entrada(evento, usuario, "CORREO", hecho),
                            cifrado.descifrar(usuario, sobre),
                            ctx));
            return Resultado.DESPACHADO;
        });
    }

    private static EntradaDespacho entrada(UUID evento, UUID usuario, String canal, String hecho) {
        return new EntradaDespacho(
                evento, usuario, canal, EVENTO_NOTIFICABLE + "_" + canal, Map.of(), true, hecho + canal);
    }
}
