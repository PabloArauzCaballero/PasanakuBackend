package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.PoliticaDeIntentos;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.identidad.infraestructura.VerificadorTotp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Persiste cada comprobación del factor aunque la rotación exterior rechace o revierta. */
@Component
public class IntentosDeRotacionTotp {
    private final Datos datos;
    private final AccesoRepositorio accesos;
    private final UsuarioRepositorio usuarios;
    private final VerificadorTotp verificador;
    private final Reloj reloj;
    private final Outbox outbox;
    private final CodigosDeRespaldo respaldos;
    private final PoliticaDeIntentos politica;
    private final TransactionTemplate transaccion;

    public IntentosDeRotacionTotp(
            Datos datos,
            AccesoRepositorio accesos,
            UsuarioRepositorio usuarios,
            VerificadorTotp verificador,
            Reloj reloj,
            Outbox outbox,
            CodigosDeRespaldo respaldos,
            PlatformTransactionManager gestor,
            @Value("${aportaya.acceso.intentos-maximos}") int maximos,
            @Value("${aportaya.acceso.duracion-bloqueo}") Duration bloqueo) {
        this.datos = datos;
        this.accesos = accesos;
        this.usuarios = usuarios;
        this.verificador = verificador;
        this.reloj = reloj;
        this.outbox = outbox;
        this.respaldos = respaldos;
        this.politica = new PoliticaDeIntentos(maximos, bloqueo);
        this.transaccion = new TransactionTemplate(gestor);
        this.transaccion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Para llamadas sin petición HTTP (por ejemplo, procesos y pruebas). */
    public void exigir(String codigo, ContextoSesion ctx) {
        exigir(codigo, ctx, "0.0.0.0", "rotacion-totp (sin HTTP)", true);
    }

    /** @param admiteRespaldo CU-195: cambiar el autenticador se puede con un codigo de respaldo; regenerarlos, no. */
    public void exigir(String codigo, ContextoSesion ctx, String ip, String agente, boolean admiteRespaldo) {
        Integer error = transaccion.execute(estado -> comprobar(codigo, ctx, ip, agente, admiteRespaldo));
        // Rechazar DESPUÉS de confirmar la transacción: el intento y el bloqueo no se deshacen.
        if (error == null) throw new IllegalStateException("La comprobación del factor no devolvió resultado");
        if (error != 0)
            throw new ErrorDeNegocio(
                    CodigoError.de(4, error),
                    error == 4
                            ? "Ese código no coincide o ya se usó. Esperá el siguiente y probá de nuevo."
                            : "Tu cuenta está bloqueada temporalmente por seguridad. Volvé a probar más tarde.");
    }
    /** Solo se invoca dentro de la transacción propia abierta por exigir. */
    private Integer comprobar(String codigo, ContextoSesion ctx, String ip, String agente, boolean admiteRespaldo) {
        return datos.conContexto(ctx.comoSistema(), dsl -> {
            var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            var usuario = ctx.usuarioId();
            accesos.serializarPorUsuario(dsl, usuario);
            if (usuarios.tieneBloqueoVigente(dsl, usuario, ahora)) return 2;
            // Metadatos de la petición; la huella solo si estaba presente en el contexto firmado.
            UUID intento = accesos.registrarIntento(
                    dsl,
                    Optional.of(usuario),
                    "ROTACION_TOTP",
                    ip,
                    agente.length() > 255 ? agente.substring(0, 255) : agente, // VARCHAR(255) del registro
                    ctx.dispositivoUsado().orElse(null),
                    ahora);
            boolean valido = verificador.validar(usuario, codigo)
                    || (admiteRespaldo
                            && respaldos.gastar(
                                    dsl,
                                    usuario,
                                    codigo,
                                    UUID.fromString(ctx.traza().id()),
                                    ahora));
            accesos.cerrarIntento(dsl, intento, valido, valido ? null : "TOKEN_VENCIDO");
            if (valido) return 0;
            if (politica.debeBloquear(
                    accesos.fallidosConsecutivos(dsl, usuario, ahora.minus(PoliticaDeIntentos.VENTANA_DE_CONTEO)))) {
                accesos.bloquear(dsl, usuario, politica.duracionDelBloqueo(), ahora);
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "identidad.acceso_bloqueado",
                                "usuario",
                                usuario,
                                Map.of("usuarioId", usuario.toString()),
                                UUID.fromString(ctx.traza().id())));
                return 5;
            }
            return 4;
        });
    }
}
