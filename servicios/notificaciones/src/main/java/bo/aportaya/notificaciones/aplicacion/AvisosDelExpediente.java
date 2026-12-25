package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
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
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.jooq.DSLContext;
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
 *
 * <p>Con la cuenta restringida la persona no puede abrir la bandeja: guardarlo ahi no es constancia. Sale recien cuando el
 * correo o el push se acepta ({@link ConstanciaAlLlegarPorFuera}).
 */
@Service
public class AvisosDelExpediente {

    static final String CONSUMIDOR = "notificaciones.expedientes";

    private final Datos datos;
    private final Consumidos consumidos;
    private final NotificacionRepositorio notificaciones;
    private final AvisoPorTodosSusCanales canales;
    private final BandejaAlAlcanceRepositorio bandeja;
    private final CalendarioHabil calendario;
    private final Outbox outbox;
    private final Reloj reloj;

    public AvisosDelExpediente(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            BandejaAlAlcanceRepositorio bandeja,
            CalendarioHabil calendario,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.notificaciones = notificaciones;
        this.canales = new AvisoPorTodosSusCanales(notificaciones, cu80);
        this.bandeja = bandeja;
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
            esperarElAcceso(dsl, n);
            AccesoDeLaCuenta acceso = bandeja.accesoDe(dsl, n.usuarioId());
            if (acceso == AccesoDeLaCuenta.NINGUNO && n.traePlazo()) {
                // No puede entrar a responder: no le corre ningun plazo y decirle una fecha seria falso. garantia lo
                // vuelve a
                // publicar cuando recupere el acceso.
                return Resultado.SIN_ACCESO;
            }
            String hecho = AvisoPorTodosSusCanales.claveDelHecho(n.aviso(), n.expedienteId(), n.usuarioId())
                    + n.marcaDelPlazo();
            var yaGuardado = notificaciones.guardadoEn(dsl, n.usuarioId(), hecho);
            if (yaGuardado.isPresent()) {
                // Si le llego y la fecha que leyo sigue vigente, no se le repite: se le repite la constancia a
                // garantia, con la
                // hora en que de verdad le llego.
                var leLlego =
                        acceso.puedeAbrirSuBandeja() ? yaGuardado : bandeja.recibidoPorFuera(dsl, n.usuarioId(), hecho);
                Instant leida = limite(n, yaGuardado.get().toInstant());
                if (n.accesoRecuperadoEn() == null
                        && leLlego.isPresent()
                        && (leida == null || !leida.isBefore(guardadoEn))) {
                    Instant original = leLlego.get().toInstant();
                    outbox.emitir(dsl, constancia(n, original, limite(n, original), ctx));
                    return Resultado.YA_AVISADO;
                }
                // El plazo empieza de nuevo: sin otro aviso, con su fecha, correria sin que la persona lo supiera.
                hecho += guardadoEn.getEpochSecond() + ":";
            }
            Instant limite = limite(n, guardadoEn);
            Map<String, String> variables = new HashMap<>(n.variables());
            n.diasHabiles().ifPresent(dias -> variables.put("dias_habiles", Integer.toString(dias)));
            if (limite != null) {
                variables.put("fecha_limite", VariablesDelAviso.fechaYHora(limite));
            }
            canales.despachar(dsl, hecho, new Aviso(textoPara(n, acceso), n.usuarioId(), variables), false, ctx);
            if (!notificaciones.hayBandejaDelHecho(dsl, n.usuarioId(), hecho)) {
                throw new IllegalStateException("El aviso del expediente " + n.expedienteId() + " no quedo guardado");
            }
            if (!acceso.puedeAbrirSuBandeja()) {
                // Guardado, pero no lo puede leer: la constancia sale cuando el correo o el push se acepte.
                return Resultado.AVISADO_SIN_CONSTANCIA;
            }
            outbox.emitir(dsl, constancia(n, guardadoEn, limite, ctx));
            return Resultado.AVISADO;
        });
    }

    /** Con la cuenta frenada el rechazo de la apelacion todavia no rige: decirle «quedo firme» seria falso. Al volver sale el definitivo. */
    private static String textoPara(Novedad n, AccesoDeLaCuenta acceso) {
        return "APELACION_RECHAZADA".equals(n.aviso()) && acceso != AccesoDeLaCuenta.COMPLETO
                ? "APELACION_RECHAZADA_EN_PAUSA"
                : n.aviso();
    }

    /**
     * {@code garantia} publica de nuevo cuando la persona recupera el acceso, y ese cambio llega aca por otro tema: puede venir
     * despues. Fallar deshace todo y Kafka lo vuelve a entregar; darlo por hecho dejaria a la persona sin aviso.
     */
    private void esperarElAcceso(DSLContext dsl, Novedad n) {
        if (n.accesoRecuperadoEn() == null) {
            return;
        }
        // La base guarda microsegundos.
        Instant recuperado = n.accesoRecuperadoEn().truncatedTo(ChronoUnit.MICROS);
        boolean alDia = bandeja.accesoDesde(dsl, n.usuarioId())
                .filter(desde -> !desde.toInstant().isBefore(recuperado))
                .isPresent();
        if (!alDia) {
            throw new IllegalStateException(
                    "Todavia no llego de identidad el acceso que recupero la persona del expediente "
                            + n.expedienteId());
        }
    }

    private Instant limite(Novedad n, Instant guardadoEn) {
        return n.diasHabiles().isPresent()
                ? PlazoHabil.limite(guardadoEn, n.diasHabiles().getAsInt(), calendario)
                        .toInstant()
                : n.limiteConocido();
    }

    private static EventoDominio constancia(Novedad n, Instant guardadoEn, Instant limite, ContextoSesion ctx) {
        return ConstanciaDeAviso.de(
                n.constancia(),
                n.expedienteId(),
                n.usuarioId(),
                guardadoEn,
                limite,
                UUID.fromString(ctx.traza().id()));
    }

    public enum Resultado {
        AVISADO,
        /** La cuenta esta restringida: ver {@link ConstanciaAlLlegarPorFuera}. */
        AVISADO_SIN_CONSTANCIA,
        YA_AVISADO,
        PLAZO_VENCIDO,
        /** Bloqueada por seguridad: no se avisa ningun plazo hasta que pueda entrar. */
        SIN_ACCESO,
        YA_PROCESADO
    }

    /**
     * Una novedad del expediente, ya con tipos. {@code aviso} es el tipo del catalogo y {@code constancia} el nombre que
     * espera {@code garantia}. El plazo llega en dias habiles si empieza a correr con este aviso, o como fecha si ya corria.
     * {@code plazoCumplido}: la fecha que termino, si el aviso es que el expediente quedo firme.
     * {@code accesoRecuperadoEn}: la cuenta estuvo bloqueada hasta entonces y el plazo empieza entero, con un aviso nuevo si o si.
     */
    public record Novedad(
            UUID eventoId,
            UUID expedienteId,
            UUID usuarioId,
            String aviso,
            String constancia,
            Map<String, String> variables,
            OptionalInt diasHabiles,
            Instant limiteConocido,
            Instant plazoCumplido,
            Instant accesoRecuperadoEn) {
        public Novedad {
            variables = Map.copyOf(variables);
        }

        /**
         * «Por vencer» y «firme» se avisan una vez por CADA plazo: si empezo de nuevo, la persona se entera de nuevo. En base 36
         * porque la clave admite 120 letras.
         */
        String marcaDelPlazo() {
            Instant plazo = limiteConocido != null ? limiteConocido : plazoCumplido;
            return plazo == null ? "" : Long.toString(plazo.getEpochSecond(), 36) + ":";
        }

        boolean traePlazo() {
            return diasHabiles.isPresent() || limiteConocido != null;
        }
    }
}
