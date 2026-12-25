package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.PlazoHabil;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-80 · debido proceso (regla 91.4): la persona se entera de que tiene un expediente, hasta cuando puede responder y que se
 * le contesto. {@code garantia} no puede contar un plazo que la persona no conoce, asi que cada aviso devuelve una
 * <b>constancia</b> ({@code notificaciones.aviso_guardado}).
 *
 * <p><b>El plazo corre desde que el aviso quedo guardado en la app.</b> Por eso la fecha limite se calcula aca, al guardarlo,
 * con {@link PlazoHabil#limite} y el calendario del catalogo, y viaja en la constancia: es la fecha que leyo la persona.
 * {@code garantia} puede dar mas plazo si la constancia le llega tarde, nunca menos: por eso el texto dice «al menos».
 *
 * <p>La marca del evento, los avisos y la constancia van en UNA transaccion. Si el aviso no quedo en la bandeja, no hay
 * constancia: falla, se reintenta y, si no se puede, el evento queda en la cola de fallos a la vista de Operaciones.
 */
@Service
public class AvisosDelExpediente {

    static final String CONSUMIDOR = "notificaciones.expedientes";
    static final String CONSTANCIA = "notificaciones.aviso_guardado";

    private final Datos datos;
    private final Consumidos consumidos;
    private final NotificacionRepositorio notificaciones;
    private final AvisoPorTodosSusCanales canales;
    private final CalendarioHabil calendario;
    private final Outbox outbox;
    private final Reloj reloj;

    public AvisosDelExpediente(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            CalendarioHabil calendario,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.notificaciones = notificaciones;
        this.canales = new AvisoPorTodosSusCanales(notificaciones, cu80);
        this.calendario = calendario;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Transactional
    public Resultado avisar(Novedad n, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, n.eventoId(), CONSUMIDOR)) {
                return Resultado.YA_PROCESADO;
            }
            // Microsegundos: lo que guarda la base, para que quien recibe la constancia haga la misma cuenta.
            Instant guardadoEn = reloj.ahora().truncatedTo(ChronoUnit.MICROS);
            if (n.limiteConocido() != null && n.limiteConocido().isBefore(guardadoEn)) {
                return Resultado.PLAZO_VENCIDO; // recordarle hoy un plazo que ya termino seria falso
            }
            String hecho = AvisoPorTodosSusCanales.claveDelHecho(n.aviso(), n.expedienteId(), n.usuarioId());
            var yaGuardado = notificaciones.guardadoEn(dsl, n.usuarioId(), hecho);
            if (yaGuardado.isPresent()) {
                // garantia lo vuelve a publicar cuando no le consta el aviso. Si la fecha que la persona leyo sigue
                // vigente, no
                // se le repite: se le repite la constancia a garantia, con la fecha en que de verdad se guardo.
                Instant original = yaGuardado.get().toInstant();
                Instant leida = limite(n, original);
                if (leida == null || !leida.isBefore(guardadoEn)) {
                    outbox.emitir(dsl, constancia(n, original, leida, ctx));
                    return Resultado.YA_AVISADO;
                }
                // Ya paso y garantia va a contar un plazo nuevo: sin otro aviso correria sin que la persona lo supiera.
                hecho += guardadoEn.getEpochSecond() + ":";
            }
            Instant limite = limite(n, guardadoEn);
            Map<String, String> variables = new HashMap<>(n.variables());
            n.diasHabiles().ifPresent(dias -> variables.put("dias_habiles", Integer.toString(dias)));
            if (limite != null) {
                variables.put("fecha_limite", VariablesDelAviso.fechaYHora(limite));
            }
            canales.despachar(dsl, hecho, new Aviso(n.aviso(), n.usuarioId(), variables), false, ctx);
            if (!notificaciones.hayBandejaDelHecho(dsl, n.usuarioId(), hecho)) {
                throw new IllegalStateException("El aviso del expediente " + n.expedienteId() + " no quedo guardado");
            }
            outbox.emitir(dsl, constancia(n, guardadoEn, limite, ctx));
            return Resultado.AVISADO;
        });
    }

    private Instant limite(Novedad n, Instant guardadoEn) {
        return n.diasHabiles().isPresent()
                ? PlazoHabil.limite(guardadoEn, n.diasHabiles().getAsInt(), calendario)
                        .toInstant()
                : n.limiteConocido();
    }

    /** El payload EXACTO de {@code contratos/pactos/notificaciones-garantia-aviso-guardado.json}. */
    private static EventoDominio constancia(Novedad n, Instant guardadoEn, Instant limite, ContextoSesion ctx) {
        Map<String, Object> carga = new LinkedHashMap<>();
        carga.put("tipo", n.constancia());
        carga.put("referenciaId", n.expedienteId().toString());
        carga.put("usuarioId", n.usuarioId().toString());
        carga.put("guardadoEn", guardadoEn.toString());
        if (limite != null) {
            carga.put("fechaLimite", limite.toString());
        }
        return new EventoDominio(
                CONSTANCIA,
                "aviso",
                n.expedienteId(),
                carga,
                UUID.fromString(ctx.traza().id()));
    }

    public enum Resultado {
        AVISADO,
        YA_AVISADO,
        PLAZO_VENCIDO,
        YA_PROCESADO
    }

    /**
     * Una novedad del expediente, ya con tipos. {@code aviso} es el tipo del catalogo y {@code constancia} el nombre que
     * espera {@code garantia}. El plazo llega en dias habiles si empieza a correr con este aviso, o como fecha si ya corria.
     */
    public record Novedad(
            UUID eventoId,
            UUID expedienteId,
            UUID usuarioId,
            String aviso,
            String constancia,
            Map<String, String> variables,
            OptionalInt diasHabiles,
            Instant limiteConocido) {
        public Novedad {
            variables = Map.copyOf(variables);
        }
    }
}
