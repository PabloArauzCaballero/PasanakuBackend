package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.LibroNoDisponible;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.Operacion;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El inbox del motor de umbrales: un aviso del libro, una evaluacion.
 *
 * <p>La operacion se pregunta FUERA de la transaccion (llamada remota). Si el libro no contesta, el aviso NO se marca como
 * consumido y la excepcion lo devuelve a la cola; si agota los reintentos, la puesta al dia por secuencia la recupera. La
 * marca y la evaluacion se confirman juntas.
 */
@Service
public class RecibirOperacionUif {

    static final String CONSUMIDOR = "cumplimiento.umbrales-uif";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000041");

    public enum Resultado {
        DUPLICADO,
        EVALUADA,
        YA_ESTABA,
        SIN_TITULAR,
        PENDIENTE
    }

    /** Lo que trae {@code nucleo_financiero.transaccion_aplicada}: que transaccion se confirmo, y nada mas. */
    public record AvisoDeOperacion(UUID eventoId, UUID correlationId, UUID transaccionId) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final OperacionesDelLibro libro;
    private final OperacionEvaluadaRepositorio evaluadas;
    private final EvaluarOperacionUif motor;
    private final Consumidos consumidos = new Consumidos("cumplimiento");

    public RecibirOperacionUif(
            Datos datos,
            TransactionTemplate transaccion,
            OperacionesDelLibro libro,
            OperacionEvaluadaRepositorio evaluadas,
            EvaluarOperacionUif motor) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.libro = libro;
        this.evaluadas = evaluadas;
        this.motor = motor;
    }

    /** El contexto con que corre el motor: proceso del sistema, nunca una persona. */
    static ContextoSesion contexto(UUID correlacion) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
    }

    public Resultado recibir(AvisoDeOperacion aviso) {
        var operacion = libro.ver(aviso.transaccionId())
                .orElseThrow(() -> new LibroNoDisponible("el libro no tiene la operacion avisada"));
        ContextoSesion ctx = contexto(aviso.correlationId());
        // La norma mide en el orden en que ocurrieron y un aviso puede adelantarse a otro de la misma persona: primero
        // se completa su ventana desde el libro y despues se mide.
        List<Operacion> ventana = operacion
                .titularId()
                .map(titular -> anteriores(titular, operacion, ctx))
                .orElse(List.of());
        return transaccion.execute(t -> {
            boolean primera = datos.conContexto(ctx, dsl -> consumidos.registrar(dsl, aviso.eventoId(), CONSUMIDOR));
            if (!primera) {
                return Resultado.DUPLICADO;
            }
            ventana.forEach(anterior -> motor.evaluar(anterior, ctx));
            return Resultado.valueOf(motor.evaluar(operacion, ctx).name());
        });
    }

    private List<Operacion> anteriores(UUID titular, Operacion operacion, ContextoSesion ctx) {
        int dias = transaccion.execute(t -> datos.conContexto(ctx, evaluadas::ventanaMasLarga));
        return libro.deLaPersona(titular, operacion.ocurridaEn().minusDays(dias)).stream()
                .filter(o -> o.titularId().equals(operacion.titularId()))
                .filter(o -> o.ocurridaEn().isBefore(operacion.ocurridaEn())
                        || o.ocurridaEn().isEqual(operacion.ocurridaEn()) && o.secuencia() < operacion.secuencia())
                .sorted(Comparator.comparing((Operacion o) -> o.ocurridaEn().toInstant())
                        .thenComparingLong(Operacion::secuencia))
                .toList();
    }
}
