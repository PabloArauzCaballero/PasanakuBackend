package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.OrdenPorSimular;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenesPorSimularRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que un operador ve y puede tomar para simular en un ambiente de prueba. Son ordenes de otras personas: cada lectura deja
 * su rastro en la misma transaccion, y si el rastro no se puede escribir no se muestra ni se toma nada.
 */
@Service
public class OrdenesPorSimular {

    /** Que se simula, con el motivo fijo que queda en el rastro. */
    public enum Clase {
        RECARGA(
                "orden_recarga",
                "CU-10: recargas de prueba (RECARGA_ACREDITAR)",
                CodigoError.de(10, 10),
                CodigoError.de(10, 11)),
        RETIRO(
                "orden_retiro",
                "CU-11: retiros de prueba (ENTREGA_EJECUTAR)",
                CodigoError.de(11, 20),
                CodigoError.de(11, 27));

        private final String entidad;
        private final String motivo;
        private final CodigoError cursorIncompleto;
        private final CodigoError propia;

        Clase(String entidad, String motivo, CodigoError cursorIncompleto, CodigoError propia) {
            this.entidad = entidad;
            this.motivo = motivo;
            this.cursorIncompleto = cursorIncompleto;
            this.propia = propia;
        }
    }

    /** @param ultima desde donde sigue la pagina que viene; vacia si no hay mas. */
    public record Pagina(List<OrdenPorSimular> items, Optional<OrdenPorSimular> ultima) {}

    private final Datos datos;
    private final OrdenesPorSimularRepositorio ordenes;
    private final Reloj reloj;

    public OrdenesPorSimular(Datos datos, OrdenesPorSimularRepositorio ordenes, Reloj reloj) {
        this.datos = datos;
        this.ordenes = ordenes;
        this.reloj = reloj;
    }

    @Transactional
    public Pagina listar(
            Clase clase,
            int limite,
            Optional<OffsetDateTime> despuesDeFecha,
            Optional<UUID> despuesDeId,
            String ip,
            ContextoSesion ctx) {
        if (despuesDeFecha.isPresent() != despuesDeId.isPresent()) {
            throw new ErrorDeNegocio(
                    clase.cursorIncompleto, "El cursor va completo: despuesDeFecha y despuesDeId juntos.");
        }
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var fecha = despuesDeFecha.orElse(null);
        var id = despuesDeId.orElse(null);
        return datos.conContexto(ctx, dsl -> {
            var filas = Datos.comoSistema(
                    dsl,
                    () -> clase == Clase.RECARGA
                            ? ordenes.recargas(dsl, ahora, fecha, id, limite + 1)
                            : ordenes.retiros(dsl, ahora, fecha, id, limite + 1));
            var items = filas.stream().limit(limite).toList();
            dejarRastro(dsl, clase, items, ip, ahora, ctx);
            return new Pagina(items, filas.size() > limite ? Optional.of(items.getLast()) : Optional.empty());
        });
    }

    /** De que negocio es ese retiro: antes de tomarlo hay que preguntarle a {@code publicidad}, fuera de la transaccion. */
    @Transactional(readOnly = true)
    public Optional<UUID> negocioDelRetiro(UUID ordenId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> Datos.comoSistema(dsl, () -> ordenes.negocioDelRetiro(dsl, ordenId)));
    }

    /**
     * La orden que se va a simular, si quien opera no tiene parte en ella. Queda en la bitacora quien contesta, a quien y que,
     * ANTES de que se mueva nada: si no se puede anotar, no se simula.
     */
    @Transactional
    public OrdenPorSimular tomar(Clase clase, UUID ordenId, String respuesta, String ip, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var orden = Datos.comoSistema(dsl, () -> buscar(dsl, clase, ordenId));
            if (orden.esDe(ctx.usuarioId())) {
                throw new ErrorDeNegocio(
                        clase.propia, "Es una operacion tuya: la tiene que simular otra persona del equipo.");
            }
            dejarRastro(dsl, clase, List.of(orden), ip, ahora, ctx);
            ordenes.anotar(
                    dsl,
                    clase.entidad,
                    orden,
                    respuesta,
                    ctx.usuarioId(),
                    ctx.rol(),
                    UUID.fromString(ctx.traza().id()),
                    ip,
                    ahora);
            return orden;
        });
    }

    /** El resultado de lo que se habia pedido con {@link #tomar}: otra linea de bitacora, la anterior no se toca. */
    @Transactional
    public void anotarResultado(Clase clase, OrdenPorSimular orden, String resultado, String ip, ContextoSesion ctx) {
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        datos.conContexto(ctx, dsl -> {
            ordenes.anotar(
                    dsl,
                    clase.entidad,
                    orden,
                    resultado,
                    ctx.usuarioId(),
                    ctx.rol(),
                    UUID.fromString(ctx.traza().id()),
                    ip,
                    ahora);
            return orden;
        });
    }

    private OrdenPorSimular buscar(DSLContext dsl, Clase clase, UUID ordenId) {
        return clase == Clase.RECARGA
                ? ordenes.recarga(dsl, ordenId).orElseThrow(() -> new ConsultarRecarga.RecargaNoEncontrada(ordenId))
                : ordenes.retiro(dsl, ordenId).orElseThrow(() -> new ConsultarRetiro.RetiroNoEncontrado(ordenId));
    }

    private static void dejarRastro(
            DSLContext dsl,
            Clase clase,
            List<OrdenPorSimular> leidas,
            String ip,
            OffsetDateTime ahora,
            ContextoSesion ctx) {
        var afectados = leidas.stream().flatMap(o -> o.interesados().stream()).collect(Collectors.toSet());
        // El rastro lo escribe el servicio: la politica no deja que quien lee anote sobre otra persona.
        Datos.comoSistema(dsl, () -> {
            afectados.forEach(afectado -> RastroDeLectura.registrar(
                    dsl, ctx.usuarioId(), afectado, "HISTORIAL_PAGOS", clase.motivo, ip, ahora));
            return afectados.size();
        });
    }
}
