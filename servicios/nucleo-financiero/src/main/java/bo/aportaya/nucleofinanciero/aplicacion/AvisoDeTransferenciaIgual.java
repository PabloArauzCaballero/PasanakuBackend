package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.infraestructura.TransferenciaIgualRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-12 (condicion 286) · no se prohibe mandar dos veces lo mismo: se avisa, y si es otra la persona lo dice.
 *
 * <p>El aviso queda guardado con la clave: desde ahi esa clave no se ejecuta sin {@code esOtro}, tampoco cuando la igual ya no es
 * reciente. Asi repetirla para averiguar que paso nunca manda plata. Y {@code esOtro} vale solo para una clave avisada: en cualquier otra
 * se mira igual que si no viniera.
 */
@Component
public class AvisoDeTransferenciaIgual {

    static final String OPERACION = "TRANSFERENCIA_IGUAL_AVISADA";
    /** Menos que en el retiro: a una persona se le manda dos veces lo mismo mas seguido que a un banco. */
    private static final Duration VENTANA = Duration.ofMinutes(5);
    /** El aviso no caduca con las respuestas repetibles: sin el, la clave volveria a mover plata. */
    private static final Duration SE_RECUERDA = Duration.ofDays(3650);

    private static final ObjectMapper JSON = new ObjectMapper();

    private final LibroDeBilletera libro;
    private final RegistroDeIdempotencia registro;
    private final Reloj reloj;
    private final TransferenciaIgualRepositorio iguales = new TransferenciaIgualRepositorio();

    public AvisoDeTransferenciaIgual(LibroDeBilletera libro, RegistroDeIdempotencia registro, Reloj reloj) {
        this.libro = libro;
        this.registro = registro;
        this.reloj = reloj;
    }

    /** La otra, tal como se le dijo a la persona. */
    public record Aviso(UUID transaccionId, Instant ejecutadaEn) {

        ErrorDeNegocio comoRechazo() {
            return new ErrorDeNegocio(
                    CodigoError.de(12, 25),
                    "Ya mandaste lo mismo a esta persona hace poco. No se movio nada: si este envio es distinto, confirmalo.",
                    detalle());
        }

        private Map<String, Object> detalle() {
            return Map.of("transaccionId", transaccionId.toString(), "ejecutadaEn", ejecutadaEn.toString());
        }

        private String guardado() {
            try {
                return JSON.writeValueAsString(detalle());
            } catch (JsonProcessingException imposible) {
                throw new IllegalStateException("Dos textos siempre se escriben", imposible);
            }
        }

        private static Aviso de(String guardado) {
            try {
                var j = JSON.readTree(guardado);
                return new Aviso(
                        UUID.fromString(j.path("transaccionId").asText()),
                        Instant.parse(j.path("ejecutadaEn").asText()));
            } catch (JsonProcessingException roto) {
                throw new IllegalStateException("El aviso guardado no se puede leer", roto);
            }
        }
    }

    /**
     * Vacio: se puede hacer. Si no, el aviso YA QUEDO GUARDADO en esta transaccion: quien llama la confirma y recien despues rechaza.
     * Las iguales se turnan con un candado propio y no con la billetera, que {@link CU12TransferirSaldo} toma en orden de identificador
     * junto con la otra: tomarla antes trabaria a dos personas que se mandan a la vez.
     */
    Optional<Aviso> antesDeHacer(DSLContext dsl, EntradaTransferencia entrada, boolean esOtra, ContextoSesion ctx) {
        String lote = entrada.cuentaOrigenId() + "|" + entrada.destinoId() + "|"
                + entrada.monto().monto().toPlainString() + "|"
                + entrada.monto().moneda();
        String huella = sha256(lote);
        // AP-CU12-06: la clave avisada para una transferencia no sirve para confirmar otra.
        var avisada = registro.buscar(
                        dsl, ctx.usuarioId(), OPERACION, entrada.claveIdempotencia(), huella, CodigoError.de(12, 6))
                .map(Aviso::de);
        // Tambien la confirmada: la que venga detras tiene que verla.
        libro.bloquearIdempotencia(dsl, Optional.of(ctx.usuarioId()), OPERACION, "igual|" + lote);
        if (avisada.isPresent()) {
            return esOtra ? Optional.empty() : avisada;
        }
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var aviso = iguales.buscar(
                        dsl,
                        ctx.usuarioId(),
                        entrada.cuentaOrigenId(),
                        entrada.destinoId(),
                        entrada.monto(),
                        ahora.minus(VENTANA))
                .map(hecha ->
                        new Aviso(hecha.transaccionId(), hecha.ejecutadaEn().toInstant()));
        aviso.ifPresent(a -> registro.guardar(
                dsl,
                ctx.usuarioId(),
                OPERACION,
                entrada.claveIdempotencia(),
                huella,
                422,
                a.guardado(),
                ahora,
                ahora.plus(SE_RECUERDA)));
        return aviso;
    }

    private static String sha256(String texto) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }
}
