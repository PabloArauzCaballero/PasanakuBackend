package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.CuentasPorActivarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H4.S3.M4 · el lado de identidad del pacto {@code contratos/pactos/kyc-identidad-verificacion-resuelta.json}.
 *
 * <p>Hasta el corte de kyc, aprobar un expediente activaba la cuenta en la MISMA transaccion de identidad
 * ({@code RevisionRepositorio.java:195-235}). Con el expediente en otro servicio esa transaccion ya no existe: kyc publica
 * {@code kyc.verificacion_resuelta} y identidad, duena de la cuenta, hace aca lo mismo que hacia alla:
 *
 * <ul>
 *   <li>una APROBADA pasa la cuenta de {@code PENDIENTE_VERIFICACION} a {@code ACTIVO} y fija {@code nivel_kyc}, que en
 *       identidad es una PROYECCION del nivel que decide kyc (AMB-F7). La precondicion va en la escritura: un evento
 *       tardio no reactiva una cuenta bloqueada ni dada de baja;
 *   <li>sobre una cuenta ya {@code ACTIVO}, una APROBADA de nivel mas alto sube {@code nivel_kyc} (nunca lo baja);
 *   <li>asigna el rol {@code PARTICIPANTE} con quien decidio como otorgante ({@code ON CONFLICT DO NOTHING});
 *   <li>una RECHAZADA no cambia la cuenta (tampoco lo hacia antes);
 *   <li>una APROBADA sobre una cuenta que sigue {@code INCOMPLETO_KYC} llego antes que su {@code verificacion_iniciada}
 *       (son dos topicos, sin orden entre si): se RECHAZA para que se reintente, y no se marca. Darla por atendida dejaba a
 *       la persona aprobada en revision para siempre. Agotados los reintentos va a la cola muerta, de donde se reprocesa, y
 *       la alarma ALR-41 cuenta a quien quedo asi.
 * </ul>
 *
 * <p><b>Idempotente por evento</b> (regla 98.3.4): la marca en {@code identidad.evento_consumido} va en la MISMA
 * transaccion que la activacion. El mismo evento dos veces activa una sola vez; si la transaccion falla, tampoco queda
 * la marca y el reproceso la vuelve a intentar.
 */
@Service
public class ActivacionPorVerificacionKyc {

    public static final String CONSUMIDOR = "identidad.verificaciones-resueltas";

    /** El mismo proceso del expediente que ya usa identidad ({@code CU02GuardarFotoDelExpediente.PROCESO_EXPEDIENTE}). */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000002");

    private static final Set<String> DECISIONES = Set.of("APROBADA", "RECHAZADA");
    private static final Set<String> NIVELES = Set.of("BASICO", "INTERMEDIO", "COMPLETO", "NINGUNO");

    public enum Resultado {
        ACTIVADA,
        NIVEL_SUBIDO,
        SIN_CAMBIO,
        RECHAZADA,
        DUPLICADO
    }

    /** La carga del pacto, ya leida del sobre. Sin datos de personas. */
    public record VerificacionResuelta(
            UUID eventoId,
            UUID correlationId,
            UUID verificacionId,
            UUID usuarioId,
            String decision,
            String nivelKyc,
            UUID revisadaPor) {

        public VerificacionResuelta {
            if (!DECISIONES.contains(decision)) {
                throw new IllegalArgumentException("decision fuera del pacto: " + decision);
            }
            if (!NIVELES.contains(nivelKyc)) {
                throw new IllegalArgumentException("nivelKyc fuera del pacto: " + nivelKyc);
            }
        }
    }

    private final Datos datos;
    private final CuentasPorActivarRepositorio cuentas = new CuentasPorActivarRepositorio();
    private final Consumidos consumidos = new Consumidos("identidad");

    public ActivacionPorVerificacionKyc(Datos datos) {
        this.datos = datos;
    }

    @Transactional
    public Resultado aplicar(VerificacionResuelta e) {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            if (!"APROBADA".equals(e.decision())) {
                return Resultado.RECHAZADA;
            }
            // Bajo candado: si la iniciada se esta aplicando a la vez, se la espera en vez de leer el estado de antes.
            boolean sinIniciar = Datos.comoSistema(dsl, () -> dsl.fetchOptional(
                            "SELECT estado FROM identidad.usuario WHERE id = ? FOR UPDATE", e.usuarioId())
                    .map(fila -> "INCOMPLETO_KYC".equals(fila.get(0, String.class)))
                    .orElse(false));
            if (sinIniciar) {
                throw new IllegalStateException("La verificacion " + e.verificacionId()
                        + " llego aprobada antes que iniciada: se reintenta cuando la cuenta pase a revision.");
            }
            return Datos.comoSistema(dsl, () -> {
                boolean activada = cuentas.activar(dsl, e.usuarioId(), e.nivelKyc());
                boolean subida = !activada && cuentas.subirNivel(dsl, e.usuarioId(), e.nivelKyc());
                cuentas.hacerParticipante(dsl, e.usuarioId(), e.revisadaPor());
                if (activada) {
                    return Resultado.ACTIVADA;
                }
                return subida ? Resultado.NIVEL_SUBIDO : Resultado.SIN_CAMBIO;
            });
        });
    }
}
