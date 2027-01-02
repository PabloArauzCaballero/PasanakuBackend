package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.identidad.infraestructura.VerificacionCelularRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Manda por WhatsApp el codigo que confirma el celular del alta (CU-01, ADR-100).
 *
 * <p>Sin enumeracion de cuentas: nunca se mira si el numero ya tiene una. El codigo sale igual, a quien tiene el
 * telefono, y la respuesta es la misma; si habia cuenta, lo resuelve el alta con su senuelo.
 */
@Service
public class SolicitarVerificacionCelular {

    private final VerificacionCelularRepositorio repositorio;
    private final CodigoPorWhatsApp pasarela;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public SolicitarVerificacionCelular(
            VerificacionCelularRepositorio repositorio,
            CodigoPorWhatsApp pasarela,
            Reloj reloj,
            TransactionTemplate transaccion) {
        this.repositorio = repositorio;
        this.pasarela = pasarela;
        this.reloj = reloj;
        this.transaccion = transaccion;
    }

    public record Resultado(
            UUID verificacionId, String destinoEnmascarado, OffsetDateTime expiraEn, long reenviarEnSegundos) {}

    public Resultado ejecutar(String telefono, UUID idempotencia, String ip, String agente, ContextoSesion ctx) {
        return mandar(telefono, idempotencia, ip, agente, false, ctx);
    }

    /** CU-04 §2a: el codigo de quien no tiene otro canal. Tiene su parte de los topes, que el alta no puede gastar. */
    Resultado paraEntrar(String telefono, String ip, String agente, ContextoSesion ctx) {
        return mandar(telefono, UUID.randomUUID(), ip, agente, true, ctx);
    }

    private Resultado mandar(
            String telefono,
            UUID idempotencia,
            String ip,
            String agente,
            boolean deIngreso,
            ContextoSesion ctx) {
        if (!pasarela.habilitado()) {
            throw noDisponible();
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var preparada = transaccion.execute(s -> repositorio.preparar(telefono, idempotencia, ip, agente, ahora, deIngreso, ctx));
        var expira = preparada.expiraEn();
        if (preparada.nueva()) {
            // Fuera de la transaccion: una llamada de red adentro la deja abierta esperando a la pasarela.
            var envio = pasarela.enviar(telefono);
            if (envio.estado() == CodigoPorWhatsApp.Envio.Estado.INCIERTO) {
                // Puede llegar: la fila queda confirmable y no se invalida el codigo anterior, que quizas sea el
                // vigente.
                transaccion.executeWithoutResult(s -> repositorio.quizasEnviada(preparada.id(), ahora, ctx));
            } else if (envio.estado() != CodigoPorWhatsApp.Envio.Estado.ENVIADO) {
                transaccion.executeWithoutResult(s -> repositorio.noEnviada(preparada.id(), ahora, ctx));
                throw rechazo(envio);
            } else {
                transaccion.executeWithoutResult(s -> repositorio.enviada(preparada.id(), telefono, ahora, ctx));
            }
            // La vigencia que se muestra es la menor de las dos: el codigo vence en la pasarela.
            var deLaPasarela = ahora.plusSeconds(envio.vigenciaSegundos());
            if (envio.vigenciaSegundos() > 0 && deLaPasarela.isBefore(expira)) {
                expira = deLaPasarela;
            }
        }
        return new Resultado(preparada.id(), preparada.destino(), expira, preparada.reenviarEnSegundos());
    }

    private static ErrorDeNegocio rechazo(CodigoPorWhatsApp.Envio envio) {
        return switch (envio.estado()) {
            case SIN_WHATSAPP ->
                new ErrorDeNegocio(CodigoError.de(1, 24), "Ese numero no tiene WhatsApp. Revisalo o usa tu correo.");
            case ESPERAR ->
                new ErrorDeNegocio(
                        CodigoError.de(1, 25),
                        "Espera un momento antes de pedir otro codigo.",
                        Map.of("segundos", envio.esperarSegundos()));
            case NO_DISPONIBLE, ENVIADO, INCIERTO -> noDisponible();
        };
    }

    static ErrorDeNegocio noDisponible() {
        return new ErrorDeNegocio(CodigoError.de(1, 23), "No pudimos usar WhatsApp. Usa tu correo o proba mas tarde.");
    }
}
