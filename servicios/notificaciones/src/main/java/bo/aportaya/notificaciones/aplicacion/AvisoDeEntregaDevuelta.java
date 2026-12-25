package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code entregas.desembolso_devuelto} → {@code ENTREGA_DEVUELTA}: el banco devolvio el cobro y la persona se entera de que
 * dato corregir y de que su plata sigue reservada. Un aviso por orden devuelta.
 *
 * <p>Se arma SOLO con lo que trae el evento, como los avisos del ciclo: preguntarle los datos a entregas ({@link
 * AvisosConsultados}) lo dejaria apagado mientras esa consulta no exista, y es un aviso que no puede faltar.
 */
@Service
public class AvisoDeEntregaDevuelta {

    public static final String ENTREGA_DEVUELTA = "ENTREGA_DEVUELTA";
    static final String CONSUMIDOR = "notificaciones.desembolso_devuelto";

    public enum Resultado {
        AVISADO,
        /** entregas no sabe quien cobra ese turno: no hay a quien avisar. */
        SIN_DESTINATARIO,
        YA_PROCESADO
    }

    /** {@code motivo}: el codigo de entregas, nunca el texto del banco. */
    public record DesembolsoDevuelto(
            UUID eventoId, UUID ordenId, Optional<UUID> usuarioId, BigDecimal monto, String moneda, String motivo) {}

    private final Datos datos;
    private final Consumidos consumidos;
    private final EnvioDelHecho envio;

    public AvisoDeEntregaDevuelta(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.envio = new EnvioDelHecho(notificaciones, cu80);
    }

    @Transactional
    public Resultado avisar(DesembolsoDevuelto hecho, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, hecho.eventoId(), CONSUMIDOR)) {
                return Resultado.YA_PROCESADO;
            }
            if (hecho.usuarioId().isEmpty()) {
                return Resultado.SIN_DESTINATARIO;
            }
            envio.registrar(
                    dsl,
                    ENTREGA_DEVUELTA,
                    hecho.usuarioId().get(),
                    ENTREGA_DEVUELTA + ":" + hecho.ordenId() + ":",
                    VariablesDelAviso.entregaDevuelta(hecho.monto(), hecho.moneda(), hecho.motivo()),
                    ctx);
            return Resultado.AVISADO;
        });
    }
}
