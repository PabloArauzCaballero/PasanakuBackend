package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.AfectadosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.IncidenteSeguridadRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-55 · la constancia de que a una persona afectada le quedo guardado su aviso. Idempotente en dos capas: la marca del mensaje
 * y la primera fecha, que no se mueve. La ultima constancia deja el incidente notificado en la misma transaccion.
 */
@Service
public class AnotarAvisoAlAfectado {

    static final String CONSUMIDOR = "cumplimiento.aviso-al-afectado";

    private final Datos datos;
    private final Consumidos consumidos;
    private final IncidenteSeguridadRepositorio incidentes;
    private final AfectadosRepositorio afectados;
    private final CU55AvisarALosAfectados cu55;

    public AnotarAvisoAlAfectado(
            Datos datos,
            IncidenteSeguridadRepositorio incidentes,
            AfectadosRepositorio afectados,
            CU55AvisarALosAfectados cu55,
            @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.consumidos = new Consumidos(esquema);
        this.incidentes = incidentes;
        this.afectados = afectados;
        this.cu55 = cu55;
    }

    @Transactional
    public Resultado anotar(Constancia c, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            if (!consumidos.registrar(dsl, c.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            var incidente = incidentes
                    .estado(dsl, c.incidenteId())
                    .orElseThrow(() -> new ConstanciaQueNoCorresponde(c.incidenteId()));
            if (!afectados.esAfectado(dsl, c.incidenteId(), c.usuarioId())) {
                // Contar a quien no se aviso como afectado haria figurar un incidente como notificado sin estarlo.
                throw new ConstanciaQueNoCorresponde(c.incidenteId());
            }
            if (!afectados.anotarAviso(dsl, c.incidenteId(), c.usuarioId(), c.guardadoEn())) {
                return Resultado.YA_CONSTABA;
            }
            cu55.cerrarSiLeLlegoATodos(dsl, incidente, ctx);
            return Resultado.ANOTADO;
        });
    }

    public enum Resultado {
        ANOTADO,
        YA_CONSTABA,
        DUPLICADO
    }

    public record Constancia(UUID eventoId, UUID incidenteId, UUID usuarioId, OffsetDateTime guardadoEn) {}

    /** Lleva el incidente, nunca a la persona (regla 90.2.1). */
    public static final class ConstanciaQueNoCorresponde extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        ConstanciaQueNoCorresponde(UUID incidenteId) {
            super("La constancia no es de un afectado confirmado del incidente " + incidenteId);
        }
    }
}
