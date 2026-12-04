package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CorreoDeVerificacion;
import bo.aportaya.identidad.infraestructura.GeneradorDeCodigoDeCorreo;
import bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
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

    public SolicitarVerificacionCorreo(
            VerificacionCorreoRepositorio repositorio,
            CorreoDeVerificacion correo,
            Reloj reloj,
            TransactionTemplate transaccion,
            GeneradorDeCodigoDeCorreo codigos) {
        this.repositorio = repositorio;
        this.correo = correo;
        this.reloj = reloj;
        this.transaccion = transaccion;
        this.codigos = codigos;
    }

    public Resultado ejecutar(String destino, UUID idempotencia, String ip, String agente, ContextoSesion ctx) {
        // El mismo rechazo que da CU-01 al final del alta (AP-CU01-03 con el campo), pero
        // en el paso donde se escribe el correo: mandar un codigo a un correo que ya
        // tiene cuenta hace llenar el formulario entero para rebotar en el ultimo boton.
        boolean yaActiva =
                Boolean.TRUE.equals(transaccion.execute(s -> repositorio.correoConCuentaActiva(destino, ctx)));
        if (yaActiva) {
            throw new ErrorDeNegocio(
                    CodigoError.de(1, 3),
                    "Ya hay una cuenta con ese correo. Usa otro o recupera el acceso.",
                    Map.of("campo", "correo"));
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var preparada = transaccion.execute(s -> repositorio.preparar(destino, idempotencia, ip, agente, ahora, ctx));
        if (preparada == null || !preparada.nueva()) {
            return resultado(preparada != null ? preparada.salida() : null);
        }
        Duration vigencia = Duration.between(ahora, preparada.salida().expiraEn());
        try {
            // Codigo fijo de TEST (P2): no se manda correo (R-B-07). Igual pasa a ENVIADO, que es el estado que
            // la confirmacion exige: el canal de entrega de ese codigo es la configuracion del entorno.
            if (codigos.seEnviaPorCorreo()) {
                correo.enviarCodigo(destino, preparada.codigo(), vigencia);
            }
            transaccion.executeWithoutResult(
                    s -> repositorio.marcarEnviada(preparada.salida().verificacionId(), ahora, ctx));
            return resultado(preparada.salida());
        } catch (RuntimeException fallo) {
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
