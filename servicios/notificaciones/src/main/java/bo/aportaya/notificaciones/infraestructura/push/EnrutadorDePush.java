package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush.AvisoPush;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * El adaptador de mensajeria de CU-83 con el canal PUSH conectado a {@link ProveedorDePush}; los demas canales siguen
 * por el adaptador que habia ({@code MensajeriaSimulada}). Es el {@code @Primary} que arma {@link ConfiguracionDePush}.
 *
 * <p>Cada push dice que paso y abre su pantalla: el hecho se lee por el envio ({@link HechoDelEnvio}) y su texto, fijo y
 * sin datos de nadie (C4), sale de {@link AvisoEnPantallaBloqueada}. Un hecho sin texto seguro todavia —o que no se pudo
 * leer— sale con el texto general de la configuracion y abre la bandeja: el aviso no se pierde por eso.
 *
 * <p>Resultados: entregado → aceptado; token invalido → se marca el canal y se informa {@code TOKEN_INVALIDO} (CU-83
 * reprograma hasta su tope y lo manda a cola muerta); no disponible → {@code PROVEEDOR_NO_DISPONIBLE} (reintento con
 * backoff y tope de CU-83). Nunca se loguea el token.
 */
public class EnrutadorDePush implements AdaptadorMensajeria {

    private static final Logger LOG = LoggerFactory.getLogger(EnrutadorDePush.class);

    private final AdaptadorMensajeria otrosCanales;
    private final ProveedorDePush proveedor;
    private final CanalesDePush canales;
    private final HechoDelEnvio hechos;
    private final String titulo;
    private final String cuerpo;

    public EnrutadorDePush(
            AdaptadorMensajeria otrosCanales,
            ProveedorDePush proveedor,
            CanalesDePush canales,
            HechoDelEnvio hechos,
            String titulo,
            String cuerpo) {
        this.otrosCanales = otrosCanales;
        this.proveedor = proveedor;
        this.canales = canales;
        this.hechos = hechos;
        this.titulo = titulo;
        this.cuerpo = cuerpo;
    }

    @Override
    public Resultado enviar(
            String proveedorCodigo, Canal canal, String destinatario, UUID envioId, String claveIdempotencia) {
        if (canal != Canal.PUSH) {
            return otrosCanales.enviar(proveedorCodigo, canal, destinatario, envioId, claveIdempotencia);
        }
        var entrega = proveedor.entregar(destinatario, claveIdempotencia, avisoDe(envioId));
        return switch (entrega.estado()) {
            case ENTREGADO -> new Resultado(true, entrega.idExterno(), null);
            case TOKEN_INVALIDO -> {
                int marcadas = canales.marcarNoAlcanzable(destinatario);
                LOG.info("push {}: token invalido, canales marcados NO_ALCANZABLE: {}", envioId, marcadas);
                yield new Resultado(false, null, "TOKEN_INVALIDO");
            }
            case NO_DISPONIBLE, CON_ERROR, SIN_RESPUESTA -> new Resultado(false, null, "PROVEEDOR_NO_DISPONIBLE");
        };
    }

    private AvisoPush avisoDe(UUID envioId) {
        var hecho = hechoDe(envioId);
        var texto = hecho.flatMap(AvisoEnPantallaBloqueada::de)
                .orElseGet(() -> new AvisoEnPantallaBloqueada(titulo, cuerpo, AvisoEnPantallaBloqueada.BANDEJA));
        String ruta = hecho.filter(AvisoEnPantallaBloqueada.SIN_ACREDITAR::equals)
                .flatMap(tipo -> rutaDeLaRecarga(envioId))
                .orElse(texto.ruta());
        return new AvisoPush(texto.titulo(), texto.cuerpo(), Map.of("envioId", envioId.toString(), "ruta", ruta));
    }

    private Optional<String> rutaDeLaRecarga(UUID envioId) {
        try {
            return hechos.rutaDeLaBandeja(envioId).filter(AvisoEnPantallaBloqueada::esRecarga);
        } catch (RuntimeException sinLectura) {
            LOG.warn(
                    "push {}: no se pudo leer la recarga ({}); abre la pantalla de siempre",
                    envioId,
                    sinLectura.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private Optional<String> hechoDe(UUID envioId) {
        try {
            return hechos.tipoDe(envioId);
        } catch (RuntimeException sinLectura) {
            LOG.warn(
                    "push {}: no se pudo leer el hecho ({}); sale con el texto general",
                    envioId,
                    sinLectura.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
