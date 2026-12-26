package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.ConTurno;
import bo.aportaya.identidad.dominio.CorteDeCredencial;
import bo.aportaya.identidad.dominio.PerfilDeAcceso;
import bo.aportaya.identidad.dominio.PoliticaDeClave;
import bo.aportaya.identidad.dominio.VentanaDeEnfriamiento;
import bo.aportaya.identidad.dominio.puertos.HasheadorDeCredencial;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-09 · Cambiar la credencial.
 *
 * <p>Todo en una transaccion: la clave vieja al historial, el hash nuevo, el corte de
 * sesiones y el evento. Si el corte quedara fuera del commit habria un instante con
 * la clave nueva puesta y las sesiones viejas vivas — y ese instante es justo el que
 * un atacante necesita.
 *
 * <p>El candado por persona es el mismo del ingreso y de la recuperacion, y se toma ANTES de leer la clave: un ingreso o un
 * segundo cambio que se cruzan terminan antes, y su sesion se cierra, o empiezan despues, y se comparan con la clave nueva.
 */
@Service
public class CU09CambiarCredencial {

    private final Datos datos;
    private final UsuarioRepositorio usuarios;
    private final CredencialRepositorio credenciales;
    private final HasheadorDeCredencial hasheador;
    private final AccesoRepositorio accesos;
    private final FrenoDelCambioDeClave freno;
    private final Outbox outbox;
    private final Reloj reloj;

    public CU09CambiarCredencial(
            Datos datos,
            UsuarioRepositorio usuarios,
            CredencialRepositorio credenciales,
            HasheadorDeCredencial hasheador,
            AccesoRepositorio accesos,
            FrenoDelCambioDeClave freno,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.usuarios = usuarios;
        this.credenciales = credenciales;
        this.hasheador = hasheador;
        this.accesos = accesos;
        this.freno = freno;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    @ConTurno
    @Transactional
    public SalidaCambio ejecutar(EntradaCambio entrada, ContextoSesion ctx, PoliticaDeClave politica) {
        UUID usuario = ctx.usuarioId();

        return datos.conContexto(ctx, dsl -> {
            accesos.serializarPorUsuario(dsl, usuario);
            // Despues del candado: la espera se cuenta desde que le toco, no desde que llego.
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            if (!entrada.esRestablecimientoAsistido()) {
                freno.exigirSinEspera(dsl, usuario, ahora);
            }
            String hashActual = usuarios.hashDeCredencial(dsl, usuario)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(9, 1), "No encontramos tu credencial."));

            if (!entrada.esRestablecimientoAsistido() && !hasheador.coincide(entrada.claveActual(), hashActual)) {
                freno.anotarFallo(dsl, ctx, entrada.origen(), ahora);
                return SalidaCambio.rechazado(new ErrorDeNegocio(CodigoError.de(9, 1), "La clave actual no coincide."));
            }
            // El historial guarda las anteriores; la vigente entra recien al reemplazarla.
            if (hasheador.coincide(entrada.claveNueva(), hashActual)) {
                throw rechazo(PoliticaDeClave.MotivoDeRechazo.REUTILIZADA);
            }

            politica.evaluar(
                            entrada.claveNueva(),
                            credenciales.historialDe(dsl, usuario),
                            hasheador::coincide,
                            credenciales.telefonoDe(dsl, usuario).orElse(null),
                            entrada.documento().orElse(null))
                    .ifPresent(motivo -> {
                        throw rechazo(motivo);
                    });

            PerfilDeAcceso perfil = usuarios.perfilDe(dsl, usuario);
            CorteDeCredencial corte = CorteDeCredencial.para(perfil);

            // El operador no completa su restablecimiento con el token: lo abre. Sin
            // la aprobacion de otra identidad, no hay cambio.
            if (perfil.esOperador()
                    && entrada.esRestablecimientoAsistido()
                    && entrada.aprobadoPor().isEmpty()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(9, 9), "Este restablecimiento necesita la aprobacion de otra persona.");
            }

            credenciales.archivar(dsl, usuario, hashActual, ahora);
            credenciales.reemplazar(dsl, usuario, hasheador.hashear(entrada.claveNueva()), ahora);

            Optional<UUID> sobreviviente = corte.alcanzaALaSesionActual() ? Optional.empty() : entrada.sesionActual();
            int cerradas = credenciales.cerrarSesiones(dsl, usuario, sobreviviente, corte.motivo(), ahora);
            if (corte.quitaLaConfianzaDeLosDispositivos()) {
                credenciales.quitarConfianza(dsl, usuario);
            }

            VentanaDeEnfriamiento enfriamiento = VentanaDeEnfriamiento.desde(ahora, entrada.duracionDelEnfriamiento());

            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "identidad.credencial_cambiada",
                            "usuario",
                            usuario,
                            Map.of("usuarioId", usuario.toString()),
                            UUID.fromString(ctx.traza().id())));

            return new SalidaCambio(cerradas, enfriamiento, corte, Optional.empty());
        });
    }

    private static ErrorDeNegocio rechazo(PoliticaDeClave.MotivoDeRechazo motivo) {
        int numero = motivo == PoliticaDeClave.MotivoDeRechazo.REUTILIZADA ? 3 : 2;
        return new ErrorDeNegocio(CodigoError.de(9, numero), mensajeDe(motivo));
    }

    private static String mensajeDe(PoliticaDeClave.MotivoDeRechazo motivo) {
        return switch (motivo) {
            case DEMASIADO_CORTA -> "Esa clave es demasiado corta.";
            case DERIVADA_DE_DATOS_PERSONALES -> "No uses tu telefono ni tu documento dentro de la clave.";
            case REUTILIZADA -> "Ya usaste esa clave antes. Elegi una nueva.";
        };
    }

    public record EntradaCambio(
            char[] claveActual,
            char[] claveNueva,
            Optional<UUID> sesionActual,
            Optional<UUID> aprobadoPor,
            Optional<String> documento,
            boolean esRestablecimientoAsistido,
            Duration duracionDelEnfriamiento,
            InvitacionesDeCuenta.Origen origen) {}

    /** @param rechazo la clave actual no coincidio: no se cambio nada, y el fallo queda al confirmar. Quien llama lo lanza despues */
    public record SalidaCambio(
            int sesionesCerradas,
            VentanaDeEnfriamiento enfriamiento,
            CorteDeCredencial corte,
            Optional<ErrorDeNegocio> rechazo) {

        static SalidaCambio rechazado(ErrorDeNegocio motivo) {
            return new SalidaCambio(0, null, null, Optional.of(motivo));
        }
    }
}
