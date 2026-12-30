package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.RepartoDeCorreos.Parte;
import bo.aportaya.identidad.dominio.TurnosDeCalculo;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio.Politica;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CupoDeCorreosEnBase;
import bo.aportaya.identidad.infraestructura.PersonaQueRecuperaRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §4 · la PERSONA que olvido su clave pide un codigo de un solo uso a su correo ya confirmado (ADR-099). El personal
 * interno no pasa por aca: lo suyo es a cuatro ojos ({@link RecuperacionesDeAcceso}).
 *
 * <p><b>El correo solo no alcanza.</b> El codigo sale unicamente si el pedido viene de un telefono donde esa persona ya
 * habia ingresado; desde otro va por la via asistida. Ademas, asi nadie gasta el cupo ni manda correos a otra persona.
 *
 * <p><b>El pedido no dice nada:</b> responde lo mismo exista o no la cuenta, sea o no un telefono conocido, y tarda lo
 * mismo, porque el correo sale despues, fuera de la respuesta.
 */
@Service
public class CU09PedirClaveOlvidada {

    private static final Logger LOG = LoggerFactory.getLogger(CU09PedirClaveOlvidada.class);

    /** El proceso del sistema que actua: todavia no hay sesion de nadie. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000906");

    /** Cada uno usa UNA conexion: con los turnos del ingreso (dos cada uno) queda lejos del total. */
    private static final int PEDIDOS_A_LA_VEZ = 3;

    private static final Duration ESPERA_POR_LUGAR = Duration.ofSeconds(5);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final UsuarioRepositorio usuarios;
    private final AccesoRepositorio accesos;
    private final CorreoDeAccesoRepositorio correos;
    private final PersonaQueRecupera persona;
    private final PersonaQueRecuperaRepositorio dispositivos;
    private final ClaveOlvidadaRepositorio codigos;
    private final EnvioDeClaveOlvidada envio;
    private final CupoDeCorreosEnBase cupo;
    private final Semaphore aLaVez = new Semaphore(PEDIDOS_A_LA_VEZ, true);
    private final Reloj reloj;
    private final int erroresPorDia;
    private final PisoDeRespuesta piso;
    private final SecureRandom azar = new SecureRandom();

    public CU09PedirClaveOlvidada(
            Datos datos,
            TransactionTemplate transaccion,
            UsuarioRepositorio usuarios,
            AccesoRepositorio accesos,
            CorreoDeAccesoRepositorio correos,
            PersonaQueRecuperaRepositorio personas,
            ClaveOlvidadaRepositorio codigos,
            EnvioDeClaveOlvidada envio,
            CupoDeCorreosEnBase cupo,
            Reloj reloj,
            @Value("${aportaya.acceso.recuperacion.errores-por-dia:6}") int erroresPorDia,
            @Value("${aportaya.identidad.sin-enumeracion.piso-ms:0}") long pisoMs) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.usuarios = usuarios;
        this.accesos = accesos;
        this.correos = correos;
        this.persona = new PersonaQueRecupera(usuarios, personas);
        this.dispositivos = personas;
        this.codigos = codigos;
        this.envio = envio;
        this.cupo = cupo;
        this.reloj = reloj;
        this.erroresPorDia = erroresPorDia;
        this.piso = new PisoDeRespuesta(pisoMs);
    }

    /** El identificador es el telefono E.164 o el correo, como en el ingreso. */
    public record Pedido(UUID pedidoId, String identificador, String huella) {}

    /** Lo mismo para todos: sale de la politica, nunca de la cuenta. */
    public record Recibido(int vigenciaSegundos, int esperaParaReenviarSegundos) {}

    /** Un codigo para mandar. El plano solo vive aca y en el correo. */
    record PorEnviar(
            UUID pedidoId, String destino, String codigo, Duration vigencia, UUID reserva, ContextoSesion ctx) {
        @Override
        public String toString() {
            return "PorEnviar[pedidoId=" + pedidoId + "]";
        }
    }

    public Recibido solicitar(Pedido pedido, InvitacionesDeCuenta.Origen origen) {
        long inicio = piso.iniciar();
        try {
            ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, origen.traza());
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            Preparado listo = deAPocos(() -> preparar(pedido, origen, ctx, ahora));
            listo.correo().ifPresent(this::mandar);
            return new Recibido(
                    listo.politica().vigenciaSegundos(), listo.politica().esperaEntrePedidosSegundos());
        } finally {
            piso.completar(inicio);
        }
    }

    /**
     * De a pocos: adentro se espera el candado de la persona con una conexion tomada, y sin tope los que esperan se quedarian con
     * todas. Es un cupo aparte de los turnos del ingreso, para no ocuparlos. Se pide antes de mirar la cuenta: quedarse sin lugar
     * contesta lo mismo para cualquiera. No incluye el envio ni la espera del piso.
     */
    private Preparado deAPocos(Supplier<Preparado> trabajo) {
        boolean entro = false;
        try {
            entro = aLaVez.tryAcquire(ESPERA_POR_LUGAR.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
        }
        if (!entro) {
            throw new ServicioNoDisponible(
                    TurnosDeCalculo.SIN_TURNO, "Hay muchos pedidos a la vez. Proba de nuevo en unos segundos.", 5);
        }
        try {
            return trabajo.get();
        } finally {
            aLaVez.release();
        }
    }

    private record Preparado(Politica politica, Optional<PorEnviar> correo) {}

    private Preparado preparar(
            Pedido pedido, InvitacionesDeCuenta.Origen origen, ContextoSesion ctx, OffsetDateTime ahora) {
        Politica politica = enTransaccion(ctx, dsl -> codigos.politica(dsl, ahora));
        try {
            return new Preparado(
                    politica,
                    enTransaccion(ctx, dsl -> emitirSiCorresponde(dsl, pedido, politica, origen, ctx, ahora)));
        } catch (RuntimeException fallo) {
            noSePudo(fallo);
            return new Preparado(politica, Optional.empty());
        }
    }

    private void mandar(PorEnviar correo) {
        try {
            envio.mandar(correo);
        } catch (RuntimeException fallo) {
            noSePudo(fallo);
        }
    }

    /** Solo se llega con una cuenta que existe: contestar distinto lo diria. Sin el mensaje, que puede traer datos del pedido. */
    private static void noSePudo(RuntimeException fallo) {
        LOG.error(
                "clave-olvidada: no se pudo emitir el codigo ({})",
                fallo.getClass().getSimpleName());
    }

    /** Todo acceso a la base de este caso de uso pasa por aca: la transaccion y, adentro, el contexto de la sesion. */
    private <T> T enTransaccion(ContextoSesion ctx, Function<DSLContext, T> acto) {
        return transaccion.execute(estado -> datos.conContexto(ctx, acto));
    }

    private Optional<PorEnviar> emitirSiCorresponde(
            DSLContext dsl,
            Pedido pedido,
            Politica politica,
            InvitacionesDeCuenta.Origen origen,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        Optional<UUID> cuenta = pedido.identificador().indexOf('@') >= 0
                ? usuarios.porCorreo(dsl, pedido.identificador())
                : usuarios.porTelefono(dsl, pedido.identificador());
        if (cuenta.isEmpty()) {
            return Optional.empty();
        }
        UUID usuario = cuenta.get();
        accesos.serializarPorUsuario(dsl, usuario);
        Optional<String> correo =
                persona.puede(dsl, usuario, ahora) ? correos.correoVerificadoDe(dsl, usuario) : Optional.empty();
        if (correo.isEmpty()) {
            return Optional.empty();
        }
        Optional<UUID> dispositivo = dispositivos.dispositivoConocido(dsl, usuario, pedido.huella());
        if (dispositivo.isEmpty()
                || !codigos.hayCupo(dsl, usuario, politica, ahora)
                || codigos.erroresDelDia(dsl, usuario, ahora) >= erroresPorDia) {
            return Optional.empty();
        }
        String codigo = nuevoCodigo(politica.digitos());
        boolean emitido = codigos.emitir(
                dsl,
                new ClaveOlvidadaRepositorio.Nuevo(
                        pedido.pedidoId(),
                        usuario,
                        dispositivo.get(),
                        codigo,
                        correo.get(),
                        origen.ip(),
                        origen.agente(),
                        UUID.fromString(origen.traza().id())),
                politica,
                ahora);
        if (!emitido) {
            return Optional.empty();
        }
        var lugar = cupo.pedir(dsl, Parte.RECUPERACION, usuario, origen.ip());
        if (!lugar.hay()) {
            // La respuesta es la de siempre: contestar otra cosa diria que la cuenta existe. Un codigo anterior sigue
            // sirviendo.
            LOG.warn(
                    "clave-olvidada: sin lugar en el cupo ({}); el pedido {} se descarta",
                    lugar.motivo(),
                    pedido.pedidoId());
            codigos.descartar(dsl, pedido.pedidoId(), ahora);
            return Optional.empty();
        }
        codigos.invalidarAnteriores(dsl, usuario, pedido.pedidoId(), ahora);
        return Optional.of(new PorEnviar(
                pedido.pedidoId(),
                correo.get(),
                codigo,
                Duration.ofSeconds(politica.vigenciaSegundos()),
                lugar.reserva(),
                ctx));
    }

    private String nuevoCodigo(int digitos) {
        StringBuilder codigo = new StringBuilder(digitos);
        for (int i = 0; i < digitos; i++) {
            codigo.append(azar.nextInt(10));
        }
        return codigo.toString();
    }
}
