package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio.Caso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-230 · Explicar, devolver y cerrar un caso (R-CTB-26). Quien lo explica no lo cierra ni se lo devuelve, y no se cierra
 * mientras el ultimo control siga dando distinto. La base exige lo mismo; aca se le contesta a la persona con su codigo.
 */
@Service
public class ResolverCasoContable {

    private static final String ABIERTO = "ABIERTO";
    private static final String EXPLICADO = "EXPLICADO";

    private final Datos datos;
    private final CasosContablesRepositorio casos;
    private final Reloj reloj;

    public ResolverCasoContable(Datos datos, CasosContablesRepositorio casos, Reloj reloj) {
        this.datos = datos;
        this.casos = casos;
        this.reloj = reloj;
    }

    @Transactional
    public void explicar(UUID casoId, String explicacion, ContextoSesion ctx) {
        conElCaso(
                casoId,
                ABIERTO,
                ctx,
                (dsl, caso) -> casos.explicar(
                        dsl,
                        casoId,
                        ctx.usuarioId(),
                        explicacion.strip(),
                        reloj.ahora().atOffset(ZoneOffset.UTC)));
    }

    @Transactional
    public void devolver(UUID casoId, String motivo, ContextoSesion ctx) {
        conElCaso(casoId, EXPLICADO, ctx, (dsl, caso) -> {
            exigirOtraPersona(caso, ctx);
            casos.devolver(dsl, casoId, ctx.usuarioId(), motivo.strip());
        });
    }

    @Transactional
    public void cerrar(UUID casoId, ContextoSesion ctx) {
        conElCaso(casoId, EXPLICADO, ctx, (dsl, caso) -> {
            exigirOtraPersona(caso, ctx);
            if (!casos.yaDaIgual(dsl, caso)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(230, 4),
                        "El último control todavía no da igual. El caso se cierra cuando la diferencia esté corregida.");
            }
            casos.cerrar(dsl, casoId, ctx.usuarioId(), reloj.ahora().atOffset(ZoneOffset.UTC));
        });
    }

    private void conElCaso(UUID casoId, String estado, ContextoSesion ctx, BiConsumer<DSLContext, Caso> paso) {
        datos.conContexto(ctx, dsl -> {
            var caso = casos.bloquear(dsl, casoId).orElseThrow(CasoContableNoEncontrado::new);
            if (!caso.estado().equals(estado)) {
                throw new ConflictoDeEstado(
                        CodigoError.de(230, 2), "Este caso ya cambió. Actualizá la página para ver cómo está.");
            }
            paso.accept(dsl, caso);
            return caso.id();
        });
    }

    private static void exigirOtraPersona(Caso caso, ContextoSesion ctx) {
        if (caso.explicadoPor().filter(ctx.usuarioId()::equals).isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(230, 3), "Vos explicaste este caso: lo tiene que revisar otra persona.");
        }
    }
}
