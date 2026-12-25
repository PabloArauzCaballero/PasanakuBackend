package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.AdaptadorEnUso;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Actual;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Consumo;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.EncendidoPor;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Medicion;
import bo.aportaya.notificaciones.infraestructura.CambioDeProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.MetricasDeProveedores;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * E6 · Cómo está trabajando cada proveedor de mensajería: el adaptador que corre, si entra al enrutamiento, su latencia y
 * tasa de error (Prometheus, 24 horas) y sus envíos y costo (base propia, 30 días). Lo que no se midió queda vacío.
 */
@Service
public class ConsultarOperacionDeProveedores {

    public static final int DIAS_DE_CONSUMO = 30;
    private static final Pattern DIRECCION = Pattern.compile(
            "https://[A-Za-z0-9.-]+(:\\d+)?(/[^\\s\"'<>]*)?|http://(localhost|127\\.0\\.0\\.1)(:\\d+)?(/[^\\s\"'<>]*)?");

    public record Fila(
            UUID proveedorId,
            AdaptadorEnUso adaptador,
            boolean encendido,
            EncendidoPor encendidoPor,
            boolean sePuedeEncender,
            Medicion medicion,
            Consumo consumo) {}

    public record Operacion(
            boolean metricasDisponibles, OffsetDateTime consumoDesde, Optional<String> tableros, List<Fila> filas) {}

    private final Datos datos;
    private final CambioDeProveedorRepositorio repo;
    private final MetricasDeProveedores metricas;
    private final AdaptadoresConectados adaptadores;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;
    private final Optional<String> tableros;

    public ConsultarOperacionDeProveedores(
            Datos datos,
            CambioDeProveedorRepositorio repo,
            MetricasDeProveedores metricas,
            AdaptadoresConectados adaptadores,
            Reloj reloj,
            PlatformTransactionManager gestor,
            @Value("${aportaya.tableros.url:}") String tableros) {
        this.tableros = Optional.of(tableros.strip()).filter(url -> !url.isEmpty());
        if (this.tableros.isPresent() && !DIRECCION.matcher(this.tableros.get()).matches()) {
            // Regla 90.3.4: una direccion mal escrita no llega a la pantalla como un enlace roto o ajeno.
            throw new IllegalStateException("TABLEROS_URL tiene que ser https:// (o http:// en esta misma maquina)");
        }
        this.datos = datos;
        this.repo = repo;
        this.metricas = metricas;
        this.adaptadores = adaptadores;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(gestor);
        this.transaccion.setReadOnly(true);
    }

    /** La transacción cierra antes de preguntarle a Prometheus: no se retiene una conexión mientras contesta. */
    public Operacion consultar(ContextoSesion ctx) {
        OffsetDateTime desde =
                reloj.ahora().atZone(Reloj.ZONA).toOffsetDateTime().minusDays(DIAS_DE_CONSUMO);
        record DeLaBase(List<Actual> proveedores, Map<UUID, Consumo> consumo) {}
        var base = transaccion.execute(
                estado -> datos.conContexto(ctx, dsl -> new DeLaBase(repo.proveedores(dsl), repo.consumo(dsl, desde))));
        var medido = metricas.delUltimoDia();
        Map<String, Medicion> porCodigo = medido.orElse(Map.of());
        return new Operacion(
                medido.isPresent(),
                desde,
                tableros,
                base.proveedores().stream()
                        .map(p -> fila(
                                p,
                                porCodigo.getOrDefault(p.codigo(), Medicion.NINGUNA),
                                base.consumo().getOrDefault(p.id(), Consumo.NADA)))
                        .toList());
    }

    private Fila fila(Actual p, Medicion medicion, Consumo consumo) {
        EncendidoPor quien = GobiernoDeProveedor.encendidoPor(p.codigo(), p.canales());
        // La misma regla que enruta (ProveedorRepositorio.activos): Gmail lo enciende el entorno, no su fila.
        boolean encendido = quien == EncendidoPor.ENTORNO ? adaptadores.correoReal() : p.activo();
        return new Fila(
                p.id(),
                adaptadores.de(p.codigo(), p.canales()),
                encendido,
                quien,
                quien == EncendidoPor.OPERADORES && adaptadores.sePuedeEncender(p.codigo(), p.canales()),
                medicion,
                consumo);
    }
}
