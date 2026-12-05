package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H4.S3.M4 · el lado de identidad del pacto {@code contratos/pactos/kyc-identidad-verificacion-iniciada.json}.
 *
 * <p>Hasta el corte, quien abrio la cuenta sin documento lo enviaba a identidad, y en la MISMA transaccion se guardaba
 * el documento y la cuenta pasaba de {@code INCOMPLETO_KYC} a {@code PENDIENTE_VERIFICACION}
 * ({@code CU02IniciarVerificacion}). El documento ahora es de kyc, que publica {@code kyc.verificacion_iniciada}; la
 * cuenta es de identidad, que hace aca la misma transicion, con la precondicion en el UPDATE: una cuenta que ya no esta
 * {@code INCOMPLETO_KYC} (la del alta, que nace pendiente, o una suspendida) no se toca.
 *
 * <p><b>Idempotente por evento</b> (98.3.4): la marca en {@code identidad.evento_consumido} va en la MISMA transaccion.
 */
@Service
public class RevisionPorVerificacionKyc {

    public static final String CONSUMIDOR = "identidad.verificaciones-iniciadas";

    /** El mismo proceso del expediente que usa {@link ActivacionPorVerificacionKyc}. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000002");

    private static final Set<String> NIVELES = Set.of("BASICO", "INTERMEDIO", "AVANZADO", "NINGUNO");

    public enum Resultado {
        EN_REVISION,
        SIN_CAMBIO,
        DUPLICADO
    }

    /** La carga del pacto, ya leida del sobre. Sin datos de personas. */
    public record VerificacionIniciada(
            UUID eventoId, UUID correlationId, UUID verificacionId, UUID usuarioId, String nivelSolicitado) {

        public VerificacionIniciada {
            if (!NIVELES.contains(nivelSolicitado)) {
                throw new IllegalArgumentException("nivelSolicitado fuera del pacto: " + nivelSolicitado);
            }
        }
    }

    private final Datos datos;
    private final RegistroRepositorio registros;
    private final Consumidos consumidos = new Consumidos("identidad");

    public RevisionPorVerificacionKyc(Datos datos, RegistroRepositorio registros) {
        this.datos = datos;
        this.registros = registros;
    }

    @Transactional
    public Resultado aplicar(VerificacionIniciada e) {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            boolean paso = Datos.comoSistema(dsl, () -> registros.pasarARevisionSiFaltabaDocumento(dsl, e.usuarioId()));
            return paso ? Resultado.EN_REVISION : Resultado.SIN_CAMBIO;
        });
    }
}
