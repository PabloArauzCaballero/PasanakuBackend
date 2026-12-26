package bo.aportaya.notificaciones.infraestructura.correo;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.dominio.Canal;
import java.util.Optional;
import java.util.UUID;

/**
 * The CU-83 adapter with the CORREO channel of the {@link #PROVEEDOR} catalog row connected to the Gmail API; every
 * other channel and provider keeps going through the adapter it had (the simulator). {@code ConfiguracionDePush} puts
 * the push router in front of this one: push → e-mail → simulator.
 *
 * <p>Without the Gmail client configured, an envio routed to {@link #PROVEEDOR} is NOT accepted
 * ({@code PROVEEDOR_NO_CONFIGURADO}): falling through to the simulator would mark as sent an e-mail nobody sent.
 */
public class EnrutadorDeCorreo implements AdaptadorMensajeria {

    /** The catalog row ({@code proveedor_mensajeria.codigo}) that the Gmail API serves. */
    public static final String PROVEEDOR = "CORREO_GMAIL_API";

    static final String PROVEEDOR_NO_CONFIGURADO = "PROVEEDOR_NO_CONFIGURADO";
    static final String SIN_CONTENIDO = "SIN_CONTENIDO";

    private final AdaptadorMensajeria otrosCanales;
    private final Optional<CorreoPorGmail> gmail;
    private final ContenidoDelEnvio contenidos;
    private final CupoDeCorreo cupo;

    public EnrutadorDeCorreo(
            AdaptadorMensajeria otrosCanales,
            Optional<CorreoPorGmail> gmail,
            ContenidoDelEnvio contenidos,
            CupoDeCorreo cupo) {
        this.otrosCanales = otrosCanales;
        this.gmail = gmail;
        this.contenidos = contenidos;
        this.cupo = cupo;
    }

    @Override
    public Resultado enviar(
            String proveedorCodigo, Canal canal, String destinatario, UUID envioId, String claveIdempotencia) {
        if (canal != Canal.CORREO || !PROVEEDOR.equals(proveedorCodigo)) {
            return otrosCanales.enviar(proveedorCodigo, canal, destinatario, envioId, claveIdempotencia);
        }
        if (gmail.isEmpty()) {
            return new Resultado(false, null, PROVEEDOR_NO_CONFIGURADO);
        }
        var prioridad = cupo.prioridadDe(envioId);
        if (!cupo.hayLugar(prioridad)) {
            return new Resultado(false, null, CupoDeCorreo.TOPE_DIARIO);
        }
        Resultado resultado = contenidos
                .de(envioId)
                .map(c -> gmail.get().enviar(destinatario, c.asunto(), c.texto(), claveIdempotencia))
                .orElseGet(() -> new Resultado(false, null, SIN_CONTENIDO));
        if (resultado.aceptado()) {
            cupo.salioUno(prioridad);
        }
        return resultado;
    }
}
