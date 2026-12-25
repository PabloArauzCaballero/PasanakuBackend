package bo.aportaya.identidad.aplicacion;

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
 *   <li>asigna el rol {@code PARTICIPANTE} con quien decidio como otorgante ({@code ON CONFLICT DO NOTHING});
 *   <li>una RECHAZADA no cambia la cuenta (tampoco lo hacia antes).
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
            // Tambien desde INCOMPLETO_KYC: «iniciada» y «resuelta» son dos topicos con grupos de consumo distintos,
            // sin
            // orden garantizado (con atraso, «resuelta» puede llegar primero y la cuenta quedaba sin activar para
            // siempre).
            int activadas = Datos.comoSistema(
                    dsl,
                    () -> dsl.execute(
                            """
                            UPDATE identidad.usuario
                               SET estado = 'ACTIVO', nivel_kyc = ?
                             WHERE id = ? AND estado IN ('PENDIENTE_VERIFICACION', 'INCOMPLETO_KYC')
                            """,
                            e.nivelKyc(),
                            e.usuarioId()));
            Datos.comoSistema(
                    dsl,
                    () -> dsl.execute(
                            """
                            INSERT INTO identidad.asignacion_rol
                              (usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en)
                            SELECT ?, r.id, 'GLOBAL', NULL, ?, now()
                              FROM identidad.rol r
                             WHERE r.codigo = 'PARTICIPANTE'
                            ON CONFLICT DO NOTHING
                            """,
                            e.usuarioId(),
                            e.revisadaPor()));
            return activadas == 1 ? Resultado.ACTIVADA : Resultado.SIN_CAMBIO;
        });
    }
}
