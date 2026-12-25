package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.dominio.puertos.CupoDeCorreos;
import bo.aportaya.identidad.infraestructura.GeneradorDeCodigoDeCorreo;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** Prepara y entrega por Gmail el OTP de correo previo al alta. */
@Service
public class SolicitarVerificacionCorreo {

    private final VerificacionCorreoRepositorio repositorio;
    private final CorreoDeVerificacion correo;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;
    private final GeneradorDeCodigoDeCorreo codigos;
    private final AvisarAlDuenioDelCorreo avisoAlDuenio;
    private final CupoDeCorreos cupo;
    private final PisoDeRespuesta piso;

    @org.springframework.beans.factory.annotation.Autowired
    public SolicitarVerificacionCorreo(
            VerificacionCorreoRepositorio repositorio,
            CorreoDeVerificacion correo,
            Reloj reloj,
            TransactionTemplate transaccion,
            GeneradorDeCodigoDeCorreo codigos,
            AvisarAlDuenioDelCorreo avisoAlDuenio,
            CupoDeCorreos cupo,
            @org.springframework.beans.factory.annotation.Value("${aportaya.identidad.sin-enumeracion.piso-ms:0}")
                    long pisoMs) {
        this(repositorio, correo, reloj, transaccion, codigos, avisoAlDuenio, cupo, new PisoDeRespuesta(pisoMs));
    }

    SolicitarVerificacionCorreo(
            VerificacionCorreoRepositorio repositorio,
            CorreoDeVerificacion correo,
            Reloj reloj,
            TransactionTemplate transaccion,
            GeneradorDeCodigoDeCorreo codigos,
            AvisarAlDuenioDelCorreo avisoAlDuenio,
            CupoDeCorreos cupo,
            PisoDeRespuesta piso) {
        this.cupo = cupo;
        this.avisoAlDuenio = avisoAlDuenio;
        this.piso = piso;
        this.repositorio = repositorio;
        this.correo = correo;
        this.reloj = reloj;
        this.transaccion = transaccion;
        this.codigos = codigos;
    }

    /**
     * F1.L4.M13 · sin enumeracion: un correo que ya tiene cuenta recibe la MISMA respuesta (202, mismo cuerpo, mismo
     * margen de tiempo) que uno libre. La solicitud se prepara igual (mismos limites, misma idempotencia, mismo estado),
     * pero el codigo NO se manda a quien escribe: a la persona dueña se le avisa («alguien intento abrir una cuenta con
     * tus datos...») por su canal verificado, con tope. Ese codigo nunca sale, asi que no se puede confirmar.
     */
    public Resultado ejecutar(String destino, UUID idempotencia, String ip, String agente, ContextoSesion ctx) {
        long inicio = piso.iniciar();
        try {
            return solicitar(destino, idempotencia, ip, agente, ctx);
        } finally {
            piso.completar(inicio);
        }
    }

    private Resultado solicitar(String destino, UUID idempotencia, String ip, String agente, ContextoSesion ctx) {
        boolean yaActiva =
                Boolean.TRUE.equals(transaccion.execute(s -> repositorio.correoConCuentaActiva(destino, ctx)));
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var preparada = transaccion.execute(s -> repositorio.preparar(destino, idempotencia, ip, agente, ahora, ctx));
        if (preparada == null || !preparada.nueva()) {
            return resultado(preparada != null ? preparada.salida() : null);
        }
        Duration vigencia = Duration.between(ahora, preparada.salida().expiraEn());
        try {
            // Codigo fijo de TEST (P2): no se manda correo (R-B-07). Igual pasa a ENVIADO, que es el estado que
            // la confirmacion exige: el canal de entrega de ese codigo es la configuracion del entorno.
            if (yaActiva) {
                avisoAlDuenio.avisar(destino, ctx);
            } else if (codigos.seEnviaPorCorreo()) {
                correo.enviarCodigo(destino, preparada.codigo(), vigencia);
            }
            transaccion.executeWithoutResult(
                    s -> repositorio.marcarEnviada(preparada.salida().verificacionId(), ahora, ctx));
            return resultado(preparada.salida());
        } catch (RuntimeException fallo) {
            cupo.devolver(preparada.reserva(), fallo);
            transaccion.executeWithoutResult(
                    s -> repositorio.invalidarPorFalloDeEnvio(preparada.salida().verificacionId(), ahora, ctx));
            throw new ErrorDeNegocio(CodigoError.de(1, 7), "No pudimos enviar el correo. Intenta nuevamente.");
        }
    }

    private static Resultado resultado(VerificacionCorreoRepositorio.Solicitada salida) {
        return new Resultado(salida.verificacionId(), salida.destinoEnmascarado(), salida.expiraEn());
    }

    public record Resultado(UUID verificacionId, String destinoEnmascarado, OffsetDateTime expiraEn) {}
}
