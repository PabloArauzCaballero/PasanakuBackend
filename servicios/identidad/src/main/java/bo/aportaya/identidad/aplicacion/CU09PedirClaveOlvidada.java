package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio;
import bo.aportaya.identidad.infraestructura.ClaveOlvidadaRepositorio.Politica;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.PersonaQueRecuperaRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-09 §4 · la PERSONA que olvido su clave pide un codigo de un solo uso a su correo ya confirmado (ADR-099). El personal
 * interno no pasa por aca: lo suyo es a cuatro ojos ({@link RecuperacionesDeAcceso}).
 *
 * <p>El pedido no dice nada: responde lo mismo exista o no la cuenta, y tarda lo mismo, porque el correo sale despues,
 * fuera de la respuesta. Los pedidos no se anulan entre si, y los hechos desde un dispositivo de la persona tienen cupo
 * propio: pedir codigos para una cuenta ajena no deja a su duena sin los suyos.
 */
@Service
public class CU09PedirClaveOlvidada {

    /** El proceso del sistema que actua: todavia no hay sesion de nadie. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000906");

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final UsuarioRepositorio usuarios;
    private final AccesoRepositorio accesos;
    private final CorreoDeAccesoRepositorio correos;
    private final PersonaQueRecupera persona;
    private final PersonaQueRecuperaRepositorio dispositivos;
    private final ClaveOlvidadaRepositorio codigos;
    private final EnvioDeClaveOlvidada envio;
    private final Reloj reloj;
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
            Reloj reloj,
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
        this.reloj = reloj;
        this.piso = new PisoDeRespuesta(pisoMs);
    }

    /** El identificador es el telefono E.164 o el correo, como en el ingreso. */
    public record Pedido(UUID pedidoId, String identificador, String huella) {}

    /** Lo mismo para todos: sale de la politica, nunca de la cuenta. */
    public record Recibido(int vigenciaSegundos, int esperaParaReenviarSegundos) {}

    /** Un codigo para mandar. El plano solo vive aca y en el correo. */
    record PorEnviar(UUID pedidoId, String destino, String codigo, Duration vigencia, ContextoSesion ctx) {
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
            Politica politica = enTransaccion(ctx, dsl -> codigos.politica(dsl, ahora));
            Optional<PorEnviar> porEnviar =
                    enTransaccion(ctx, dsl -> emitirSiCorresponde(dsl, pedido, politica, origen, ctx, ahora));
            porEnviar.ifPresent(envio::mandar);
            return new Recibido(politica.vigenciaSegundos(), politica.esperaEntrePedidosSegundos());
        } finally {
            piso.completar(inicio);
        }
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
        if (!codigos.hayCupo(dsl, usuario, dispositivo, politica, ahora)) {
            return Optional.empty();
        }
        String codigo = nuevoCodigo(politica.digitos());
        boolean emitido = codigos.emitir(
                dsl,
                new ClaveOlvidadaRepositorio.Nuevo(
                        pedido.pedidoId(),
                        usuario,
                        dispositivo,
                        codigo,
                        correo.get(),
                        origen.ip(),
                        origen.agente(),
                        UUID.fromString(origen.traza().id())),
                politica,
                ahora);
        return emitido
                ? Optional.of(new PorEnviar(
                        pedido.pedidoId(), correo.get(), codigo, Duration.ofSeconds(politica.vigenciaSegundos()), ctx))
                : Optional.empty();
    }

    private String nuevoCodigo(int digitos) {
        StringBuilder codigo = new StringBuilder(digitos);
        for (int i = 0; i < digitos; i++) {
            codigo.append(azar.nextInt(10));
        }
        return codigo.toString();
    }
}
