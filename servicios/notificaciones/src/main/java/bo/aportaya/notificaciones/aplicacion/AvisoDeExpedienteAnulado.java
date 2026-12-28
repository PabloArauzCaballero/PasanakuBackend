package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.infraestructura.AvisosPreviosRepositorio;
import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-25 · se anulo un expediente por mora ({@code garantia.atraso_desestimado}, origen ANULACION): a quien se le aviso que
 * se habia abierto se le dice, una sola vez, que se anulo. A quien nunca se le aviso no se le nombra un caso que no conoce.
 *
 * <p>No dice nada de la deuda: el evento no trae si la cuota sigue pendiente, y anular el caso no la paga. Tampoco el motivo,
 * que es interno. No deja constancia: aca no corre ningun plazo.
 */
@Service
public class AvisoDeExpedienteAnulado {

    static final String CONSUMIDOR = "notificaciones.anulaciones";
    private static final String APERTURA = "DESCARGO_HABILITADO";
    private static final String ANULADO = "EXPEDIENTE_ANULADO";

    private final Datos datos;
    private final Consumidos consumidos;
    private final NotificacionRepositorio notificaciones;
    private final AvisoPorTodosSusCanales canales;
    private final AvisosPreviosRepositorio previos;
    private final BandejaAlAlcanceRepositorio bandeja;

    public AvisoDeExpedienteAnulado(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            AvisosPreviosRepositorio previos,
            BandejaAlAlcanceRepositorio bandeja,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.notificaciones = notificaciones;
        this.canales = new AvisoPorTodosSusCanales(notificaciones, cu80);
        this.previos = previos;
        this.bandeja = bandeja;
    }

    @Transactional
    public Resultado avisar(Anulacion a, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, a.eventoId(), CONSUMIDOR)) {
                return Resultado.YA_PROCESADO;
            }
            String apertura = AvisoPorTodosSusCanales.claveDelHecho(APERTURA, a.expedienteId(), a.usuarioId());
            var codigo = previos.codigoAvisado(dsl, a.usuarioId(), apertura);
            // Guardado en una bandeja que no puede abrir no es haberle avisado: tiene que haber salido por fuera.
            if (codigo.isEmpty()
                    || (!bandeja.accesoDe(dsl, a.usuarioId()).puedeAbrirSuBandeja()
                            && bandeja.recibidoPorFuera(dsl, a.usuarioId(), apertura)
                                    .isEmpty())) {
                return Resultado.SIN_AVISO_DE_APERTURA;
            }
            String hecho = AvisoPorTodosSusCanales.claveDelHecho(ANULADO, a.expedienteId(), a.usuarioId());
            if (notificaciones.hayBandejaDelHecho(dsl, a.usuarioId(), hecho)) {
                return Resultado.YA_AVISADO;
            }
            Map<String, String> variables =
                    Map.of("fecha", VariablesDelAviso.fechaYHora(a.ocurridoEn()), "codigo", codigo.get());
            canales.despachar(dsl, hecho, new Aviso(ANULADO, a.usuarioId(), variables), false, ctx);
            return Resultado.AVISADO;
        });
    }

    public enum Resultado {
        AVISADO,
        YA_AVISADO,
        SIN_AVISO_DE_APERTURA,
        YA_PROCESADO
    }

    public record Anulacion(UUID eventoId, UUID expedienteId, UUID usuarioId, Instant ocurridoEn) {}
}
