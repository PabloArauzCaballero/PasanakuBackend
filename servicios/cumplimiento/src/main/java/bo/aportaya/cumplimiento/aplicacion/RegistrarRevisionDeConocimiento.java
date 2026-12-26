package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento.Resultado;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.RevisionDeConocimientoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-06 · una persona de Cumplimiento registra que hizo una revision de conocimiento (R-UIF-25). Solo deja constancia: no cambia el
 * riesgo, no toca la cuenta ni abre un expediente. La proxima fecha sale de la periodicidad guardada, nunca de quien la registra.
 */
@Service
public class RegistrarRevisionDeConocimiento {

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    private final Datos datos;
    private final RevisionDeConocimientoRepositorio revisiones;
    private final CalificacionRiesgoRepositorio calificaciones;
    private final Reloj reloj;

    public RegistrarRevisionDeConocimiento(
            Datos datos,
            RevisionDeConocimientoRepositorio revisiones,
            CalificacionRiesgoRepositorio calificaciones,
            Reloj reloj) {
        this.datos = datos;
        this.revisiones = revisiones;
        this.calificaciones = calificaciones;
        this.reloj = reloj;
    }

    @Transactional
    public RevisionDeConocimiento consultar(UUID calificacionId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            noEsSuya(dsl, calificacionId, ctx);
            var revision = revisiones.vigente(dsl, calificacionId, ahora()).orElseThrow(RecursoAjeno::new);
            revisiones.anotarLectura(dsl, calificacionId, ctx);
            return revision;
        });
    }

    @Transactional
    public Registrada registrar(
            UUID calificacionId, Resultado resultado, String fundamento, String respaldo, ContextoSesion ctx) {
        String queSeMiro = fundamento.strip();
        String donde = respaldo.strip();
        return datos.conContexto(ctx, dsl -> {
            UUID persona = noEsSuya(dsl, calificacionId, ctx);
            // El mismo candado que toma quien cambia el riesgo: dos registros a la vez, o un cambio de riesgo en el
            // medio, esperan.
            calificaciones.vigenteParaCambiar(dsl, persona);
            // La hora se toma con el candado puesto: quien espero no registra con la de antes.
            OffsetDateTime ahora = ahora();
            LocalDate hoy = ahora.atZoneSameInstant(LA_PAZ).toLocalDate();
            var revision = revisiones
                    .vigente(dsl, calificacionId, ahora)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(6, 5), "El riesgo de esta persona cambio. Volve a abrir la revision."));
            var repetida = revision.anterior()
                    .filter(h -> h.esElMismoPedido(ctx.usuarioId(), resultado, queSeMiro, donde, hoy));
            if (repetida.isPresent()) {
                return new Registrada(
                        repetida.get().id(), resultado, repetida.get().fecha(), revision.venceEl(), false);
            }
            if (!revision.pendiente()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(6, 4),
                        "Esa revision no esta pendiente: ya se registro o todavia falta para que venza.");
            }
            UUID id = revisiones.registrar(dsl, revision, ctx.usuarioId(), resultado, queSeMiro, donde, hoy, ahora);
            LocalDate proxima =
                    revisiones.vigente(dsl, calificacionId, ahora).orElseThrow().venceEl();
            return new Registrada(id, resultado, hoy, proxima, true);
        });
    }

    /** De quien es, si no es de quien la pide. */
    private UUID noEsSuya(DSLContext dsl, UUID calificacionId, ContextoSesion ctx) {
        UUID persona = revisiones.deQuienEs(dsl, calificacionId).orElseThrow(RecursoAjeno::new);
        if (persona.equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(6, 3), "No podes revisar tu propia cuenta: la tiene que revisar otra persona.");
        }
        return persona;
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    /** @param esNueva falso si es la que ya habia registrado el mismo pedido */
    public record Registrada(
            UUID revisionId, Resultado resultado, LocalDate registradaEl, LocalDate proximaEl, boolean esNueva) {}
}
