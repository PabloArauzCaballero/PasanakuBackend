package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.transparencia.dominio.puertos.ConteoDeHechos;
import bo.aportaya.transparencia.dominio.puertos.CuotasPorCobrar;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * CU-72 · Encuentra asientos que no estan en ningun bloque, de cualquier grupo: abierto, cerrado o que nunca se sello. El
 * sello solo corre cuando llega un aviso; un asiento posterior al ultimo aviso de un grupo no lo ve nadie mas.
 *
 * <p>Compara cuantos asientos tiene cada grupo en el mayor con cuantos DISTINTOS sello transparencia: uno sellado dos
 * veces cuenta una. Lo reciente espera a su periodo, y cuanto depende del grupo: si le quedan cuotas por cobrar va a
 * llegar otro aviso y se espera {@code margen}; si no le queda ninguna no hay que esperar, y alcanza con
 * {@code margenSinCuotas}. No sella nada: avisa.
 */
@Service
public class ControlDeAsientosSinSellar {

    private static final int PAGINA = 500;

    private final Datos datos;
    private final TransaccionAparte transaccion;
    private final CadenaRepositorio cadenas;
    private final ConteoDeHechos mayor;
    private final CuotasPorCobrar cuotas;
    private final Reloj reloj;
    private final Duration margen;
    private final Duration margenSinCuotas;

    public ControlDeAsientosSinSellar(
            Datos datos,
            TransaccionAparte transaccion,
            CadenaRepositorio cadenas,
            ConteoDeHechos mayor,
            CuotasPorCobrar cuotas,
            Reloj reloj,
            @Value("${aportaya.sello-por-periodo.control.margen}") Duration margen,
            @Value("${aportaya.sello-por-periodo.control.margen-sin-cuotas}") Duration margenSinCuotas) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.cadenas = cadenas;
        this.mayor = mayor;
        this.cuotas = cuotas;
        this.reloj = reloj;
        this.margen = margen;
        this.margenSinCuotas = margenSinCuotas;
    }

    /** Cuantos asientos sin sellar tiene cada grupo que los tenga. Vacio si algun dueno no contesto: no se sabe. */
    public Optional<Map<UUID, Integer>> revisar(ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var viejos = faltantes(ctx, ahora.minus(margen));
        var recientes = faltantes(ctx, ahora.minus(margenSinCuotas));
        if (viejos.isEmpty() || recientes.isEmpty()) {
            return Optional.empty();
        }
        Map<UUID, Integer> faltan = new TreeMap<>(viejos.get());
        for (var g : recientes.get().entrySet()) {
            if (g.getValue().equals(faltan.get(g.getKey()))) {
                continue;
            }
            var quedan = cuotas.quedan(g.getKey());
            if (quedan.isEmpty()) {
                return Optional.empty();
            }
            if (!quedan.get()) {
                faltan.put(g.getKey(), g.getValue());
            }
        }
        return Optional.of(faltan);
    }

    private Optional<Map<UUID, Integer>> faltantes(ContextoSesion ctx, OffsetDateTime antesDe) {
        Map<UUID, Integer> faltan = new TreeMap<>();
        Optional<UUID> cursor = Optional.empty();
        while (true) {
            var pagina = mayor.pagina(antesDe, cursor, PAGINA);
            if (pagina.isEmpty()) {
                return Optional.empty();
            }
            var grupos = pagina.get();
            // Sin transaccion abierta mientras se pregunta por red: una corta por pagina.
            var sellados = transaccion.en(() ->
                    datos.conContexto(ctx, dsl -> cadenas.cuantosAsientosSellados(dsl, grupos.keySet(), antesDe)));
            UUID ultimo = null;
            for (var g : grupos.entrySet()) {
                int sinSello = g.getValue() - sellados.getOrDefault(g.getKey(), 0);
                if (sinSello > 0) {
                    faltan.put(g.getKey(), sinSello);
                }
                ultimo = g.getKey();
            }
            if (grupos.size() < PAGINA) {
                return Optional.of(faltan);
            }
            cursor = Optional.of(ultimo);
        }
    }
}
