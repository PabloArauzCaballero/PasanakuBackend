package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio.Caso;
import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio.Desde;
import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio.Paso;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio.Comparado;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio.Control;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeAsientosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-230 · lo que ve Contabilidad. El rastro de la lectura (regla 90.2.7) va en la misma transaccion: sin rastro no se muestra. */
@Service
public class ConsultarControlContable {

    /** Las diferencias van primero: con mas de estas, el problema no se mira de a una. */
    private static final int RESULTADOS = 100;

    private static final String BILLETERA = "BILLETERA";

    private final Datos datos;
    private final ControlContableRepositorio control;
    private final CasosContablesRepositorio casos;
    private final LibroDeAsientosRepositorio rastro;
    private final Reloj reloj;

    public ConsultarControlContable(
            Datos datos,
            ControlContableRepositorio control,
            CasosContablesRepositorio casos,
            LibroDeAsientosRepositorio rastro,
            Reloj reloj) {
        this.datos = datos;
        this.control = control;
        this.casos = casos;
        this.rastro = rastro;
        this.reloj = reloj;
    }

    @Transactional
    public Optional<UltimoControl> ultimo(String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var salida =
                    control.ultimo(dsl).map(c -> new UltimoControl(c, control.resultados(dsl, c.id(), RESULTADOS)));
            var billeteras = salida.stream()
                    .flatMap(u -> u.resultados().stream())
                    .filter(r -> r.comparacion().equals(BILLETERA))
                    .map(Comparado::clave);
            dejarRastro(
                    dsl,
                    billeteras,
                    salida.map(u -> u.resultados().size()).orElse(0),
                    "Control contable (CU-230)",
                    ip,
                    ctx);
            return salida;
        });
    }

    @Transactional
    public Pagina casos(boolean soloSinCerrar, Optional<Desde> desde, int limite, String ip, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            // Uno de mas para saber si hay otra pagina sin contar toda la tabla.
            var filas = casos.casos(dsl, soloSinCerrar, desde, limite + 1);
            boolean hayMas = filas.size() > limite;
            var pagina = hayMas ? filas.subList(0, limite) : filas;
            var billeteras = pagina.stream()
                    .filter(c -> c.comparacion().equals(BILLETERA))
                    .map(Caso::clave);
            dejarRastro(dsl, billeteras, pagina.size(), "Casos de diferencia contable (CU-230)", ip, ctx);
            var pasos = casos.pasos(dsl, pagina.stream().map(Caso::id).toList()).stream()
                    .collect(Collectors.groupingBy(Paso::casoId));
            var items = pagina.stream()
                    .map(c -> new CasoConPasos(c, pasos.getOrDefault(c.id(), List.of())))
                    .toList();
            var ultimo = pagina.isEmpty() ? null : pagina.get(pagina.size() - 1);
            return new Pagina(
                    items, hayMas ? Optional.of(new Desde(ultimo.abiertoEn(), ultimo.id())) : Optional.empty());
        });
    }

    private void dejarRastro(
            DSLContext dsl, Stream<String> billeteras, int cantidad, String motivo, String ip, ContextoSesion ctx) {
        var personas = casos.personasDe(dsl, billeteras.map(UUID::fromString).toList());
        rastro.registrarLectura(
                dsl,
                ctx.usuarioId(),
                personas.isEmpty() ? List.of(ctx.usuarioId()) : personas,
                motivo,
                cantidad,
                ip,
                reloj.ahora().atOffset(ZoneOffset.UTC));
    }

    public record UltimoControl(Control control, List<Comparado> resultados) {}

    public record CasoConPasos(Caso caso, List<Paso> pasos) {}

    public record Pagina(List<CasoConPasos> items, Optional<Desde> proximo) {}
}
