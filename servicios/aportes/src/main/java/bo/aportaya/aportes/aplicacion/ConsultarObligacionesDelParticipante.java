package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.ObligacionAPagar;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * B-39 · lo que la persona debe, para pagarlo desde la app sin tomar el monto de la URL (regla 91.1.5).
 *
 * <p>Solo lectura y solo de la persona de la sesion (F1.L1.M07): {@code obligacion_aporte} no lleva
 * {@code usuario_id}, asi que la pertenencia participante -> usuario la afirma {@code grupos} con
 * {@link PertenenciaDelParticipante}, fuera de cualquier transaccion (invariante 6) y fallando cerrado. Lo ajeno o
 * inexistente sale vacio y la web lo contesta 404, sin confirmar que existe.
 */
@Service
public class ConsultarObligacionesDelParticipante {

    private final Datos datos;
    private final ObligacionRepositorio obligaciones;
    private final PertenenciaDelParticipante pertenencia;
    private final PagoEnProcesoRepositorio enProceso = new PagoEnProcesoRepositorio();

    public ConsultarObligacionesDelParticipante(
            Datos datos, ObligacionRepositorio obligaciones, PertenenciaDelParticipante pertenencia) {
        this.datos = datos;
        this.obligaciones = obligaciones;
        this.pertenencia = pertenencia;
    }

    /** La obligacion, si existe y es de la persona de la sesion. */
    public Optional<ObligacionAPagar> una(UUID obligacionId, ContextoSesion ctx) {
        Optional<ObligacionAPagar> vista =
                pertenencia.enLectura(() -> datos.conContexto(ctx, dsl -> obligaciones.vista(dsl, obligacionId)));
        return vista.filter(o -> pertenencia.esDelUsuario(o.participanteId(), o.periodoId()));
    }

    /**
     * Una pagina de las abiertas, si la participacion es de la persona de la sesion. Se lee una fila de mas para
     * saber si hay pagina siguiente sin contar todo.
     */
    public Optional<Pagina> abiertas(
            UUID participanteId,
            int limite,
            Optional<LocalDate> despuesDe,
            Optional<UUID> despuesDeId,
            ContextoSesion ctx) {
        if (!pertenencia.participanteEsDemostradamenteDelUsuario(participanteId, ctx)) {
            return Optional.empty();
        }
        List<ObligacionAPagar> filas = pertenencia.enLectura(() -> datos.conContexto(
                ctx, dsl -> obligaciones.abiertasDe(dsl, participanteId, limite + 1, despuesDe, despuesDeId)));
        boolean hayMas = filas.size() > limite;
        List<ObligacionAPagar> items = hayMas ? filas.subList(0, limite) : filas;
        Optional<ObligacionAPagar> ultima = hayMas ? Optional.of(items.get(items.size() - 1)) : Optional.empty();
        return Optional.of(
                new Pagina(List.copyOf(items), ultima.map(ObligacionAPagar::vence), ultima.map(ObligacionAPagar::id)));
    }

    /** De esas obligaciones, ya autorizadas, las que tienen un pago con saldo esperando el debito. */
    public Set<UUID> conPagoEnProceso(Collection<UUID> propias, ContextoSesion ctx) {
        return pertenencia.enLectura(() -> datos.conContexto(ctx, dsl -> enProceso.entre(dsl, propias)));
    }

    public record Pagina(
            List<ObligacionAPagar> items, Optional<LocalDate> proximoDespuesDe, Optional<UUID> proximoDespuesDeId) {}
}
