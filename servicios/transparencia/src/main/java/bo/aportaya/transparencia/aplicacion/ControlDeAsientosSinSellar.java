package bo.aportaya.transparencia.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.transparencia.dominio.puertos.ConteoDeHechos;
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
 * <p>Compara cantidades, no asientos: el mayor dice cuantos tiene cada grupo y transparencia cuantos sello. Solo mira lo
 * anterior a {@code margen}, porque lo reciente espera a su periodo. No sella nada: avisa.
 */
@Service
public class ControlDeAsientosSinSellar {

    private static final int PAGINA = 500;

    private final Datos datos;
    private final TransaccionAparte transaccion;
    private final CadenaRepositorio cadenas;
    private final ConteoDeHechos mayor;
    private final Reloj reloj;
    private final Duration margen;

    public ControlDeAsientosSinSellar(
            Datos datos,
            TransaccionAparte transaccion,
            CadenaRepositorio cadenas,
            ConteoDeHechos mayor,
            Reloj reloj,
            @Value("${aportaya.sello-por-periodo.control.margen}") Duration margen) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.cadenas = cadenas;
        this.mayor = mayor;
        this.reloj = reloj;
        this.margen = margen;
    }

    /** Cuantos asientos sin sellar tiene cada grupo que los tenga. Vacio si el mayor no contesto alguna pagina. */
    public Optional<Map<UUID, Integer>> revisar(ContextoSesion ctx) {
        OffsetDateTime antesDe = reloj.ahora().atOffset(ZoneOffset.UTC).minus(margen);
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
