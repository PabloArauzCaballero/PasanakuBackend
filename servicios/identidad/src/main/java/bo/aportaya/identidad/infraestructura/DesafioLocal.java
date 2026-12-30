package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.OperacionAConfirmar;
import bo.aportaya.identidad.dominio.puertos.CodigosDeDesafio;
import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos.Lugar;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.plataforma.dominio.Reloj;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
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
 *
 * <p>Cada codigo es de UNA operacion ({@link OperacionAConfirmar}; el del ingreso, de {@code INGRESO}) y sirve solo para ella.
 */
@Component
public class DesafioLocal implements DesafioDeFactor {

    private static final Logger BITACORA = LoggerFactory.getLogger(DesafioLocal.class);
    private static final Duration VIGENCIA = Duration.ofMinutes(10);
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
        return guardar(usuarioId, OperacionAConfirmar.INGRESO, "%06d".formatted(azar.nextInt(1_000_000)));
    }

    private UUID guardar(UUID usuarioId, OperacionAConfirmar operacion, String codigo) {
        UUID id = codigos.guardar(usuarioId, operacion, codigo, reloj.ahora(), VIGENCIA);
        // El valor NUNCA se registra. Un codigo en el log es un codigo filtrado.
        BITACORA.info("desafio {} emitido para el usuario {} ({} digitos)", id, usuarioId, DIGITOS);
        return id;
    }

    @Override
    public UUID emitir(UUID usuarioId, String tipoDeFactor, String destino) {
        return emitir(usuarioId, tipoDeFactor, destino, null);
    }

    @Override
    public UUID emitir(UUID usuarioId, String tipoDeFactor, String destino, String ip) {
        if (!CORREO.equals(tipoDeFactor)) {
            return emitir(usuarioId, tipoDeFactor);
        }
        return Optional.ofNullable(
                        emitirParaIngresar(usuarioId, tipoDeFactor, destino, ip).id())
                .orElseGet(UUID::randomUUID);
    }

    @Override
    public Emision emitirParaIngresar(UUID usuarioId, String tipoDeFactor, String destino, String ip) {
        if (!CORREO.equals(tipoDeFactor)) {
            return DesafioDeFactor.super.emitirParaIngresar(usuarioId, tipoDeFactor, destino, ip);
        }
        return mandar(
                usuarioId,
                OperacionAConfirmar.INGRESO,
                () -> cupo.paraIngresar(usuarioId, ip),
                destino,
                codigo -> correo.enviarCodigoDeAcceso(destino, codigo, VIGENCIA));
    }

    @Override
    public Emision emitirPorCorreo(UUID usuarioId, String destino, OperacionAConfirmar operacion, boolean deDinero) {
        return mandar(
                usuarioId,
                operacion,
                () -> deDinero ? cupo.paraConfirmarDinero(usuarioId) : cupo.paraIngresar(usuarioId, null),
                destino,
                codigo -> correo.enviarCodigoParaConfirmar(destino, codigo, VIGENCIA, operacion.proposito()));
    }

    private Emision mandar(
            UUID usuarioId,
            OperacionAConfirmar operacion,
            Supplier<Lugar> pedirLugar,
            String destino,
            Consumer<String> entregar) {
        Instant ahora = reloj.ahora();
        if (destino == null || destino.isBlank()) {
            BITACORA.warn("codigo por correo sin destino para el usuario {}: no se envio", usuarioId);
            return Emision.noSalio(ahora);
        }
        // Un minuto entre un correo y el siguiente, salvo que el codigo se haya usado bien: errarlo no compra otro
        // correo, ni pasar de una operacion a otra. Entrar y confirmar esperan cada uno lo suyo. El que esta vivo sigue
        // sirviendo para la suya y no se cambia por uno que no va a llegar.
        Optional<Instant> proximo = codigos.ultimoSinUsar(usuarioId, operacion)
                .map(ultimo -> ultimo.plus(ENTRE_ENVIOS))
                .filter(ahora::isBefore);
        if (proximo.isPresent()) {
            return elQueHaya(usuarioId, operacion, ahora, proximo.get());
        }
        Lugar lugar = pedirLugar.get();
        if (!lugar.hay()) {
            BITACORA.warn("codigo por correo sin lugar en el cupo ({}) para el usuario {}", lugar.motivo(), usuarioId);
            return elQueHaya(usuarioId, operacion, ahora, lugar.desde().toInstant());
        }
        String codigo = "%06d".formatted(azar.nextInt(1_000_000));
        UUID id = guardar(usuarioId, operacion, codigo);
        try {
            entregar.accept(codigo);
        } catch (RuntimeException fallo) {
            // Solo el tipo de la falla: el mensaje del proveedor puede traer el destino.
            cupo.devolver(lugar.reserva(), fallo);
            codigos.descartar(usuarioId, operacion, reloj.ahora());
            BITACORA.warn(
                    "desafio {} por correo no se pudo enviar ({})",
                    id,
                    fallo.getClass().getSimpleName());
            return Emision.noSalio(ahora);
        }
        codigos.marcarEntregado(usuarioId, operacion, reloj.ahora());
        return Emision.salio(id);
    }

    /** El codigo vivo, solo si es de esta misma operacion; si no hay, o es de otra, desde cuando se puede pedir. */
    private Emision elQueHaya(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora, Instant desde) {
        return codigos.entregado(usuarioId, operacion, ahora)
                ? Emision.salio(UUID.randomUUID())
                : Emision.noSalio(desde);
    }

    @Override
    public boolean entregaPorCorreoConfirmada(UUID usuarioId) {
        return codigos.entregado(usuarioId, OperacionAConfirmar.INGRESO, reloj.ahora());
    }

    @Override
    public boolean validar(UUID usuarioId, String tipoDeFactor, String valorPresentado) {
        return validarPara(OperacionAConfirmar.INGRESO, usuarioId, tipoDeFactor, valorPresentado);
    }

    @Override
    public boolean validarPara(
            OperacionAConfirmar operacion, UUID usuarioId, String tipoDeFactor, String valorPresentado) {
        // Un solo uso: aceptado o no, el desafio se consume. Reintentar sobre el mismo codigo es exactamente lo que la
        // fuerza bruta necesita.
        return codigos.consumir(usuarioId, operacion, valorPresentado, reloj.ahora());
    }
}
