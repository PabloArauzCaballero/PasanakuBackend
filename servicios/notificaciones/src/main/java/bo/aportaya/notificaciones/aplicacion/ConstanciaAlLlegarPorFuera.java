package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.AccesoDeLaCuenta;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio.EnCola;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.PlazoHabil;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * La constancia de un aviso del expediente para quien entra pero NO puede abrir su bandeja (cuenta suspendida): sale recien cuando el
 * proveedor de correo o de push acepto el aviso, y el plazo corre desde ahi. Si nada sale, no hay constancia, el plazo no
 * corre y el caso queda en «Expedientes sin aviso» de {@code garantia}.
 *
 * <p>Va en la transaccion que marca el envio. Si algo falla aca, el envio queda igual como enviado y sin constancia: el error
 * es a favor de la persona.
 */
@Component
@Primary
public class ConstanciaAlLlegarPorFuera implements CU83DespacharLote.RespaldoAlResolver {

    private static final Logger LOG = LoggerFactory.getLogger(ConstanciaAlLlegarPorFuera.class);

    private final RespaldoDeCanales respaldos;
    private final BandejaAlAlcanceRepositorio bandeja;
    private final CalendarioHabil calendario;
    private final Outbox outbox;
    private final Reloj reloj;

    public ConstanciaAlLlegarPorFuera(
            RespaldoDeCanales respaldos,
            BandejaAlAlcanceRepositorio bandeja,
            CalendarioHabil calendario,
            Outbox outbox,
            Reloj reloj) {
        this.respaldos = respaldos;
        this.bandeja = bandeja;
        this.calendario = calendario;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @Override
    public void entregado(DSLContext dsl, EnCola envio, ContextoSesion ctx) {
        respaldos.entregado(dsl, envio, ctx);
        if (envio.canal() == Canal.IN_APP) {
            return;
        }
        dsl.execute("SAVEPOINT constancia_por_fuera");
        try {
            bandeja.avisoDe(dsl, envio.envioId()).ifPresent(aviso -> constancia(dsl, envio, aviso));
            dsl.execute("RELEASE SAVEPOINT constancia_por_fuera");
        } catch (RuntimeException fallo) {
            dsl.execute("ROLLBACK TO SAVEPOINT constancia_por_fuera");
            LOG.warn("CU-83: no se pudo dejar la constancia del envio {}", envio.envioId(), fallo);
        }
    }

    @Override
    public void fallido(DSLContext dsl, EnCola envio, ContextoSesion ctx) {
        respaldos.fallido(dsl, envio, ctx);
    }

    /**
     * Bloqueada por seguridad no corre ningun plazo, porque no puede entrar a responder. Un incidente con sus datos no le pide
     * responder: si el correo lo acepto, se entero. El push no vale: ese telefono puede estar en otras manos.
     */
    private static boolean valePorFuera(String tipo, Canal canal, AccesoDeLaCuenta acceso) {
        return acceso == AccesoDeLaCuenta.RESTRINGIDO
                || acceso == AccesoDeLaCuenta.NINGUNO
                        && canal == Canal.CORREO
                        && ConstanciaDeAviso.INCIDENTE.equals(tipo);
    }

    /** La clave es la de {@link AvisoPorTodosSusCanales#claveDelHecho}: tipo, expediente y persona. */
    private void constancia(DSLContext dsl, EnCola envio, BandejaAlAlcanceRepositorio.AvisoEnviado aviso) {
        String[] clave = aviso.clave().split(":");
        String tipo = ConstanciaDeAviso.POR_AVISO.get(clave[0]);
        if (tipo == null || !valePorFuera(tipo, envio.canal(), bandeja.accesoDe(dsl, aviso.usuarioId()))) {
            // No es de un expediente; o la constancia ya salio al guardarlo en la bandeja; o no puede entrar a
            // responder.
            return;
        }
        Instant aceptado = reloj.ahora().truncatedTo(ChronoUnit.MICROS);
        Instant limite = aviso.diasHabiles() == null
                ? null
                : PlazoHabil.limite(aceptado, Integer.parseInt(aviso.diasHabiles()), calendario)
                        .toInstant();
        outbox.emitir(
                dsl,
                ConstanciaDeAviso.de(
                        tipo, UUID.fromString(clave[1]), aviso.usuarioId(), aceptado, limite, aviso.correlationId()));
    }
}
