package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio;
import bo.aportaya.publicidad.socios.dominio.Cursor;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.Freno;
import bo.aportaya.publicidad.socios.dominio.FrenoEnCumplimiento;
import bo.aportaya.publicidad.socios.infraestructura.CoincidenciasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.FrenoDelNegocio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-143 paso 6a (E7) · lo que publicidad pone para que cumplimiento resuelva una coincidencia: la bandeja con los nombres, que
 * cumplimiento no guarda, y si alguien intervino en el alta. La decision no pasa por aca: es de cumplimiento.
 */
@Service
public class CoincidenciasDeSocio {

    private final TransaccionDeSocios tx;
    private final CoincidenciasRepositorio coincidencias;
    private final PartesDelNegocio partes;
    private final FrenoDelNegocio freno;
    private final FrenoEnCumplimiento cumplimiento;

    public CoincidenciasDeSocio(
            TransaccionDeSocios tx,
            CoincidenciasRepositorio coincidencias,
            PartesDelNegocio partes,
            FrenoDelNegocio freno,
            FrenoEnCumplimiento cumplimiento) {
        this.tx = tx;
        this.coincidencias = coincidencias;
        this.partes = partes;
        this.freno = freno;
        this.cumplimiento = cumplimiento;
    }

    public record Pagina(List<CoincidenciaDeSocio> items, Optional<String> proximoCursor) {}

    /** Como sistema, ya autorizado por la ruta: un oficial no es del area comercial y la politica de fila no lo conoce. */
    public Pagina listar(boolean frenan, Integer limite, String cursor, ContextoSesion ctx) {
        int n = Cursor.limite(limite, 20, 50);
        Optional<Cursor> desde = Cursor.leer(cursor);
        List<CoincidenciaDeSocio> filas = tx.comoSistema(
                ctx,
                dsl -> coincidencias.pagina(
                        dsl,
                        ctx.usuarioId(),
                        frenan,
                        desde.map(Cursor::marca).orElse(null),
                        desde.map(Cursor::id).orElse(null),
                        n + 1));
        Optional<String> proximo = filas.size() > n
                ? Optional.of(
                        new Cursor(filas.get(n - 1).desde(), filas.get(n - 1).cribadoId()).codificar())
                : Optional.empty();
        return new Pagina(filas.stream().limit(n).toList(), proximo);
    }

    /** Una sin resolver, o confirmada que frena al negocio; si no, 404: no queda nada que decidir. */
    public CoincidenciaDeSocio ver(UUID cribadoId, ContextoSesion ctx) {
        return tx.comoSistema(ctx, dsl -> coincidencias.una(dsl, ctx.usuarioId(), cribadoId))
                .orElseThrow(ErrorDeSocio::noEncontrado);
    }

    /** Cargo o envio el alta, o es dueno, representante o administra el negocio (R-PUB-35). */
    public boolean intervino(UUID socioId, UUID usuarioId, ContextoSesion ctx) {
        return tx.comoSistema(ctx, dsl -> coincidencias.intervino(dsl, socioId, usuarioId))
                        .orElseThrow(ErrorDeSocio::noEncontrado)
                || partes.es(socioId, usuarioId, ctx);
    }

    /**
     * Para quien mueve la plata del negocio: si esta frenado y desde que version del freno, sin el motivo. «Libre» se contesta solo si
     * cumplimiento, el dueno del dato, tambien lo dice en este momento; si no, 503 y quien pregunta espera.
     */
    public Freno freno(UUID socioId, ContextoSesion ctx) {
        Freno sabido = tx.comoSistema(ctx, dsl -> freno.estado(dsl, socioId)).orElseThrow(ErrorDeSocio::noEncontrado);
        if (!sabido.frenado() && cumplimiento.de(socioId) != FrenoEnCumplimiento.Respuesta.LIBRE) {
            throw ErrorDeSocio.noDisponible(
                    "AP-CU143-08", "Todavia no se puede confirmar: volve a preguntar en unos segundos.");
        }
        return sabido;
    }
}
