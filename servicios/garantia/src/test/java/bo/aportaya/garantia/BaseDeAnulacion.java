package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes;
import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes.Estado;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.SegundoFactorDeAnulacionPorJwt;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/** El caso de uso de anulación y sus atajos, compartidos por sus dos suites. */
abstract class BaseDeAnulacion extends BaseDeExpediente {

    protected static final String IP = "127.0.0.1";
    protected static final String MOTIVO = "Se abrio sobre la cuota equivocada";

    protected AnulacionDeExpedientes anulacion;

    @BeforeEach
    void armarAnulacion() {
        anulacion = new AnulacionDeExpedientes(
                new Datos(dsl),
                new ExpedienteRepositorio(),
                firmeza,
                new Outbox("garantia"),
                RELOJ,
                new SegundoFactorDeAnulacionPorJwt(evidencias, "aportaya-garantia"));
    }

    /** Doble de identidad: cada evidencia es un token con sus reclamos; la firma la prueba el decodificador comun. */
    protected final EvidenciasDePrueba evidencias = new EvidenciasDePrueba();

    /** La evidencia buena de {@code quien} para confirmar la anulacion de ese expediente. */
    protected String evidencia(Caso c, ContextoSesion quien) {
        return evidencias.emitir(EvidenciasDePrueba.reclamos(quien.usuarioId(), c.expedienteId(), monto(c)));
    }

    protected BigDecimal monto(Caso c) {
        return dslFixtura
                .fetchOne(
                        "SELECT monto_involucrado FROM garantia.registro_incumplimiento WHERE id = ?", c.expedienteId())
                .get(0, BigDecimal.class);
    }

    protected ContextoSesion operador() {
        return ComoElServicio.operador(contextoDe(fixtura.usuario()));
    }

    protected Estado proponer(Caso c, ContextoSesion quien) {
        return transaccion.execute(t -> anulacion.proponer(c.expedienteId(), MOTIVO, quien));
    }

    protected Estado confirmar(Caso c, UUID propuesta, ContextoSesion quien) {
        return confirmarCon(c, propuesta, evidencia(c, quien), quien);
    }

    protected Estado confirmarCon(Caso c, UUID propuesta, String evidencia, ContextoSesion quien) {
        return transaccion.execute(t -> anulacion.confirmar(c.expedienteId(), propuesta, evidencia, quien));
    }

    protected Estado rechazar(Caso c, UUID propuesta, ContextoSesion quien) {
        return transaccion.execute(t -> anulacion.rechazar(c.expedienteId(), propuesta, quien));
    }

    protected Estado consultar(Caso c, ContextoSesion quien) {
        return transaccion.execute(t -> anulacion.consultar(c.expedienteId(), quien, IP));
    }

    protected void rechazaCon(Runnable paso, String codigo) {
        assertThatThrownBy(paso::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    protected int anulaciones(Caso c) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.historial_estado_incumplimiento
                 WHERE registro_id = ? AND estado_nuevo = 'ANULADO_POR_ERROR'
                """,
                c.expedienteId());
    }

    protected int desestimados(Caso c) {
        return contar(
                """
                SELECT count(*)::int FROM garantia.evento_dominio
                 WHERE tipo = 'garantia.atraso_desestimado' AND agregado_id = ? AND payload->>'origen' = 'ANULACION'
                """,
                c.expedienteId());
    }

    protected int eventosDelExpediente(Caso c) {
        return contar("SELECT count(*)::int FROM garantia.evento_dominio WHERE agregado_id = ?", c.expedienteId());
    }
}
