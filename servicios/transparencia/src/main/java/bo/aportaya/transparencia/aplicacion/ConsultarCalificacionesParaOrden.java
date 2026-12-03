package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.transparencia.infraestructura.ComponentesDelPuntaje;
import bo.aportaya.transparencia.infraestructura.ReputacionRepositorio;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-059 · El puntaje vigente de varias personas, con los factores que lo explican, para que {@code grupos} fije el
 * orden de cobro al iniciar un grupo (CU-137: mejor puntaje primero, sin historial al final).
 *
 * <p>Es la unica lectura que entrega el puntaje EXACTO de alguien que no es quien pregunta, y por eso solo la alcanza
 * la identidad de servicio de grupos ({@code @Permiso("SERVICIO_GRUPOS")} en la ruta). {@code grupos} lo copia a su
 * foto inmutable y solo se lo muestra a su dueño: el puntaje ajeno no sale de ahi (regla 90.2.8).
 *
 * <p>Sin historial NO es cero: {@code tieneHistorial=false}, sin puntaje ni factores, como en {@link
 * ConsultarPuntaje}. Cada identificador repetido se responde una vez, en el orden de la peticion; el tope (60, el
 * {@code maxItems} del contrato) se vuelve a exigir aca porque esta clase no sabe quien la llama. Sin efecto.
 */
@Service
public class ConsultarCalificacionesParaOrden {

    private final Datos datos;
    private final ReputacionRepositorio reputaciones;

    /** El {@code maxItems} del contrato, como dato (invariante 10): el mismo tope que la ruta de etapas. */
    private final int maximoDePersonas;

    public ConsultarCalificacionesParaOrden(
            Datos datos,
            ReputacionRepositorio reputaciones,
            @Value("${aportaya.etapas.maximo-de-personas:60}") int maximoDePersonas) {
        this.datos = datos;
        this.reputaciones = reputaciones;
        this.maximoDePersonas = maximoDePersonas;
    }

    @Transactional(readOnly = true)
    public List<Calificacion> ejecutar(List<UUID> usuarios, ContextoSesion ctx) {
        var unicos = new LinkedHashSet<>(usuarios);
        if (unicos.isEmpty() || unicos.size() > maximoDePersonas || unicos.contains(null)) {
            // Sale 400 por el manejador global, como la misma violacion detectada en la ruta (regla 96.2.4).
            throw new ConstraintViolationException(
                    "usuarioId: entre 1 y " + maximoDePersonas + " personas distintas", Set.of());
        }
        return datos.conContexto(ctx, dsl -> {
            var salida = new ArrayList<Calificacion>(unicos.size());
            for (UUID usuario : unicos) {
                var puntaje = ConsultarPuntaje.puntajeVisible(dsl, reputaciones, usuario);
                if (puntaje.isEmpty()) {
                    salida.add(new Calificacion(usuario, false, null, null, null, List.of()));
                    continue;
                }
                var p = puntaje.get();
                // La politica de fila de componente_score deniega por omision, como la del puntaje: misma lectura
                // de sistema, acotada a los componentes de ESTE puntaje.
                var factores = Datos.comoSistema(dsl, () -> ComponentesDelPuntaje.de(dsl, p.id())).stream()
                        .map(c -> new Factor(c.codigo(), c.contribucion()))
                        .toList();
                salida.add(new Calificacion(usuario, true, p.puntaje(), p.modeloVersion(), p.calculadoEn(), factores));
            }
            return salida;
        });
    }

    /**
     * @param puntaje nulo sin historial (no es cero)
     * @param factores vacio sin historial
     */
    public record Calificacion(
            UUID usuarioId,
            boolean tieneHistorial,
            BigDecimal puntaje,
            String modeloVersion,
            OffsetDateTime calculadoEn,
            List<Factor> factores) {}

    /** Un factor del modelo y cuanto aporta al puntaje. */
    public record Factor(String codigo, BigDecimal contribucion) {}
}
