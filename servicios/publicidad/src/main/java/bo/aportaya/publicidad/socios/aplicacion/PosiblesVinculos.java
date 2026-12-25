package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Persona;
import bo.aportaya.publicidad.socios.dominio.Cursor;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PosibleVinculo;
import bo.aportaya.publicidad.socios.dominio.PosibleVinculo.Estado;
import bo.aportaya.publicidad.socios.infraestructura.BitacoraDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.PosiblesVinculosRepositorio;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * CU-143 paso 6a (E7, R-PUB-35) · resolver si una persona del equipo es la duena declarada de un negocio. El nombre abre la
 * duda; la cierra otra persona de cumplimiento comparando el documento.
 */
@Service
public class PosiblesVinculos {

    private final TransaccionDeSocios tx;
    private final PosiblesVinculosRepositorio vinculos;
    private final CoincidenciasDeSocio coincidencias;
    private final AccesosDeIdentidad identidad;
    private final BitacoraDelSocio bitacora;
    private final Reloj reloj;

    public PosiblesVinculos(
            TransaccionDeSocios tx,
            PosiblesVinculosRepositorio vinculos,
            CoincidenciasDeSocio coincidencias,
            AccesosDeIdentidad identidad,
            BitacoraDelSocio bitacora,
            Reloj reloj) {
        this.tx = tx;
        this.vinculos = vinculos;
        this.coincidencias = coincidencias;
        this.identidad = identidad;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    public record Vista(PosibleVinculo caso, String persona, boolean esSobreMi) {
        @Override
        public String toString() {
            return "Vista[" + caso + "]";
        }
    }

    public record Pagina(List<Vista> items, Optional<String> proximoCursor) {}

    public Pagina listar(Integer limite, String cursor, ContextoSesion ctx) {
        int n = Cursor.limite(limite, 20, 50);
        Optional<Cursor> desde = Cursor.leer(cursor);
        List<PosibleVinculo> filas = tx.comoSistema(
                ctx,
                dsl -> vinculos.pagina(
                        dsl,
                        ctx.usuarioId(),
                        desde.map(Cursor::marca).orElse(null),
                        desde.map(Cursor::id).orElse(null),
                        n + 1));
        Optional<String> proximo = filas.size() > n
                ? Optional.of(
                        new Cursor(filas.get(n - 1).desde(), filas.get(n - 1).id()).codificar())
                : Optional.empty();
        return new Pagina(vistas(filas.stream().limit(n).toList(), ctx), proximo);
    }

    public Vista resolver(UUID id, Estado decision, String motivo, ContextoSesion ctx) {
        PosibleVinculo caso = leer(id, ctx);
        if (caso.estado() != Estado.ABIERTO) {
            return repetida(caso, decision, ctx);
        }
        // Compara tambien a quien resuelve: si se llama parecido a un dueno, queda con su propio caso y no resuelve
        // este.
        if (caso.personaId().equals(ctx.usuarioId())
                || coincidencias.intervino(caso.socioId(), ctx.usuarioId(), ctx)
                || tx.comoSistema(ctx, dsl -> vinculos.tieneCasoPropio(dsl, caso.socioId(), ctx.usuarioId()))) {
            throw ErrorDeSocio.rolInsuficiente("AP-CU143-15");
        }
        var ahora = reloj.ahora().atZone(Reloj.ZONA).toOffsetDateTime();
        boolean mia = tx.comoSistema(ctx, dsl -> {
            if (vinculos.resolver(dsl, id, decision.name(), ctx.usuarioId(), motivo.trim(), ahora) != 1) {
                return false;
            }
            bitacora.anotar(
                    dsl,
                    "posible_vinculo_negocio",
                    id,
                    "CAMBIO_ESTADO",
                    true,
                    Map.of("socioId", caso.socioId().toString(), "decision", decision.name()),
                    null,
                    ctx,
                    ahora);
            return true;
        });
        PosibleVinculo resuelto = leer(id, ctx);
        return mia ? vista(resuelto, ctx) : repetida(resuelto, decision, ctx);
    }

    /** La misma decision de la misma persona, repetida, contesta lo mismo; cualquier otra llega tarde. */
    private Vista repetida(PosibleVinculo caso, Estado decision, ContextoSesion ctx) {
        if (caso.estado() != decision || !ctx.usuarioId().equals(caso.resueltoPor())) {
            throw ErrorDeSocio.conflicto("AP-CU143-17", "Otra persona ya lo resolvio.");
        }
        return vista(caso, ctx);
    }

    private PosibleVinculo leer(UUID id, ContextoSesion ctx) {
        return tx.comoSistema(ctx, dsl -> vinculos.uno(dsl, id)).orElseThrow(ErrorDeSocio::noEncontrado);
    }

    private Vista vista(PosibleVinculo caso, ContextoSesion ctx) {
        return vistas(List.of(caso), ctx).get(0);
    }

    private List<Vista> vistas(List<PosibleVinculo> casos, ContextoSesion ctx) {
        if (casos.isEmpty()) {
            return List.of();
        }
        List<UUID> personas =
                casos.stream().map(PosibleVinculo::personaId).distinct().toList();
        Map<UUID, String> nombres =
                identidad.consultar(personas).orElseThrow(CU143AltaDeSocioConKyb::dependenciaCaida).stream()
                        .collect(Collectors.toMap(Persona::usuarioId, Persona::nombreCompleto));
        return casos.stream()
                .map(c -> new Vista(
                        c,
                        nombres.getOrDefault(c.personaId(), "Persona sin cuenta"),
                        c.personaId().equals(ctx.usuarioId())))
                .toList();
    }
}
