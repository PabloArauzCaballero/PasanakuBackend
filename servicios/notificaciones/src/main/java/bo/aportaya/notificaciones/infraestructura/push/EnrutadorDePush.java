package bo.aportaya.notificaciones.infraestructura.push;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush;
import bo.aportaya.notificaciones.dominio.puertos.ProveedorDePush.AvisoPush;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * El adaptador de mensajeria de CU-83 con el canal PUSH conectado a {@link ProveedorDePush}; los demas canales siguen
 * por el adaptador que habia ({@code MensajeriaSimulada}). Es el {@code @Primary} que arma {@link ConfiguracionDePush}.
 *
 * <p>CU-83 no le pasa el texto renderizado al adaptador (solo destinatario, envio y clave): el push sale con un texto fijo
 * y sin datos de nadie (C4) y la app abre la bandeja. Brecha declarada en el REPORTE L2.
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
    private final String titulo;
    private final String cuerpo;

    public EnrutadorDePush(
            AdaptadorMensajeria otrosCanales,
            ProveedorDePush proveedor,
            CanalesDePush canales,
            String titulo,
            String cuerpo) {
        this.otrosCanales = otrosCanales;
        this.proveedor = proveedor;
        this.canales = canales;
        this.titulo = titulo;
        this.cuerpo = cuerpo;
    }

    @Override
    public Resultado enviar(
            String proveedorCodigo, Canal canal, String destinatario, UUID envioId, String claveIdempotencia) {
        if (canal != Canal.PUSH) {
            return otrosCanales.enviar(proveedorCodigo, canal, destinatario, envioId, claveIdempotencia);
        }
        var aviso = new AvisoPush(titulo, cuerpo, Map.of("envioId", envioId.toString(), "ruta", "/conversaciones"));
        var entrega = proveedor.entregar(destinatario, claveIdempotencia, aviso);
        return switch (entrega.estado()) {
            case ENTREGADO -> new Resultado(true, entrega.idExterno(), null);
            case TOKEN_INVALIDO -> {
                int marcadas = canales.marcarNoAlcanzable(destinatario);
                LOG.info("push {}: token invalido, canales marcados NO_ALCANZABLE: {}", envioId, marcadas);
                yield new Resultado(false, null, "TOKEN_INVALIDO");
            }
            case NO_DISPONIBLE -> new Resultado(false, null, "PROVEEDOR_NO_DISPONIBLE");
        };
    }
}
