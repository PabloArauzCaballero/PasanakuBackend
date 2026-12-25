package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.puertos.CodigosDeDesafio;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.plataforma.dominio.Reloj;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Adaptador local del segundo factor: el que corre por omision.
 *
 * <p>ADR-033 pide adaptador local primero, y aca eso significa que el codigo NO sale del proceso salvo por el canal
 * {@code CORREO}. Se registra que se emitio —nunca el valor— y el flujo de desarrollo queda completo sin encender ningun
 * canal.
 *
 * <p>El azar es criptografico: un codigo de seis digitos generado con {@code Math.random} se adivina, y adivinarlo es
 * entrar.
 *
 * <p>F1.L4.M16: el codigo vive en la base ({@link CodigosDeDesafio}, hash con pepper en {@code token_verificacion}), no en
 * un mapa del proceso: con {@code replicas.min: 4} el codigo emitido por una replica lo valida otra, y un reinicio no lo
 * pierde. El reloj se inyecta.
 *
 * <p>El factor {@code CORREO} es el unico que sale del proceso: se entrega con el mismo {@link CorreoDeVerificacion} que
 * confirma el correo en el alta (Gmail en TEST). Si el proveedor falla, el desafio se descarta y el ingreso sigue
 * respondiendo normalmente: no queda un codigo vivo que nadie recibio, y volver a ingresar lo pide de nuevo.
 */
@Component
public class DesafioLocal implements DesafioDeFactor {

    private static final Logger BITACORA = LoggerFactory.getLogger(DesafioLocal.class);
    private static final Duration VIGENCIA = Duration.ofMinutes(10);
    /** Si el codigo vigente salio hace menos que esto, no se manda otro: el que llego sigue sirviendo. */
    private static final Duration ENTRE_ENVIOS = Duration.ofSeconds(60);

    private static final int DIGITOS = 6;
    private static final String CORREO = "CORREO";

    private final SecureRandom azar = new SecureRandom();
    private final CorreoDeVerificacion correo;
    private final CodigosDeDesafio codigos;
    private final CupoDeCorreos cupo;
    private final Reloj reloj;

    public DesafioLocal(CorreoDeVerificacion correo, CodigosDeDesafio codigos, CupoDeCorreos cupo, Reloj reloj) {
        this.cupo = cupo;
        this.correo = correo;
        this.codigos = codigos;
        this.reloj = reloj;
    }

    @Override
    public UUID emitir(UUID usuarioId, String tipoDeFactor) {
        return guardar(usuarioId, "%06d".formatted(azar.nextInt(1_000_000)));
    }

    private UUID guardar(UUID usuarioId, String codigo) {
        UUID id = codigos.guardar(usuarioId, codigo, reloj.ahora(), VIGENCIA);
        // El valor NUNCA se registra. Un codigo en el log es un codigo filtrado.
        BITACORA.info("desafio {} emitido para el usuario {} ({} digitos)", id, usuarioId, DIGITOS);
        return id;
    }

    @Override
    public UUID emitir(UUID usuarioId, String tipoDeFactor, String destino) {
        if (!CORREO.equals(tipoDeFactor)) {
            return emitir(usuarioId, tipoDeFactor);
        }
        String codigo = "%06d".formatted(azar.nextInt(1_000_000));
        if (destino == null || destino.isBlank()) {
            UUID id = guardar(usuarioId, codigo);
            codigos.descartar(usuarioId, reloj.ahora());
            BITACORA.warn("desafio {} por correo sin destino: no se envio", id);
            return id;
        }
        Instant ahora = reloj.ahora();
        if (codigos.entregadoDesde(usuarioId, ahora.minus(ENTRE_ENVIOS), ahora)) {
            return UUID.randomUUID();
        }
        var lugar = cupo.paraIngresar(usuarioId);
        if (!lugar.hay()) {
            // El codigo que ya tenga sigue sirviendo hasta que venza: no se cambia por uno que no va a llegar.
            BITACORA.warn("desafio por correo sin lugar en el cupo ({}) para el usuario {}", lugar.motivo(), usuarioId);
            return UUID.randomUUID();
        }
        UUID id = guardar(usuarioId, codigo);
        try {
            correo.enviarCodigoDeAcceso(destino, codigo, VIGENCIA);
            codigos.marcarEntregado(usuarioId, reloj.ahora());
        } catch (RuntimeException fallo) {
            // Solo el tipo de la falla: el mensaje del proveedor puede traer el destino.
            cupo.devolver(lugar.reserva(), fallo);
            codigos.descartar(usuarioId, reloj.ahora());
            BITACORA.warn(
                    "desafio {} por correo no se pudo enviar ({})",
                    id,
                    fallo.getClass().getSimpleName());
        }
        return id;
    }

    @Override
    public boolean entregaPorCorreoConfirmada(UUID usuarioId) {
        return codigos.entregado(usuarioId, reloj.ahora());
    }

    @Override
    public boolean validar(UUID usuarioId, String tipoDeFactor, String valorPresentado) {
        // Un solo uso: aceptado o no, el desafio se consume. Reintentar sobre el mismo codigo es exactamente lo que la
        // fuerza bruta necesita.
        return codigos.consumir(usuarioId, valorPresentado, reloj.ahora());
    }
}
