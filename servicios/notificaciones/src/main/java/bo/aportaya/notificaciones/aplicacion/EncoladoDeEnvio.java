package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.EleccionDeProveedor;
import bo.aportaya.notificaciones.dominio.ParticionDeEnvio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-80 paso 5 · deja el envio en {@code envio_notificacion} y en {@code cola_envio}, para que CU-83 lo despache.
 *
 * <p>Hasta EJEC-12 nadie llamaba a {@link EnvioRepositorio#ponerEnCola}: CU-80 registraba la notificacion y la bandeja
 * pero ningun envio, y el trabajador de CU-83 recorria una cola siempre vacia (B-42).
 *
 * <p>Corre DENTRO de la transaccion de CU-80, la misma que registra la notificacion y emite el evento: o queda todo, o
 * no queda nada (skill {@code notificaciones-consentimiento}: «el encolado ocurre dentro de la transaccion del hecho»).
 */
@Component
public class EncoladoDeEnvio {

    /**
     * {@code proveedor_mensajeria} no modela la moneda de su costo (brecha del modelo 05, decision D-4 de EJEC-12): el
     * envio exige una ({@code envio_notificacion.moneda NOT NULL}, regla 91.1.2) y se registra la moneda de operacion.
     */
    static final String MONEDA_DEL_COSTO = "BOB";

    private final EnvioRepositorio envios;
    private final ProveedorRepositorio proveedores;
    private final int umbralDeSalud;
    private final int maxIntentos;

    public EncoladoDeEnvio(
            EnvioRepositorio envios,
            ProveedorRepositorio proveedores,
            @Value("${aportaya.proveedores.umbral-de-salud}") int umbralDeSalud,
            @Value("${aportaya.envios.max-intentos}") int maxIntentos) {
        this.envios = envios;
        this.proveedores = proveedores;
        this.umbralDeSalud = umbralDeSalud;
        this.maxIntentos = maxIntentos;
    }

    /** El proveedor que llevaria un envio por ese canal, o vacio si no hay ninguno activo. Se pregunta ANTES de escribir. */
    public Optional<Ruta> ruta(DSLContext dsl, Canal canal) {
        return EleccionDeProveedor.elegir(proveedores.activos(dsl), canal, List.of(), umbralDeSalud)
                .flatMap(elegido -> proveedores
                        .idDe(dsl, elegido.codigo())
                        .map(id -> new Ruta(id, elegido.codigo(), elegido.costoPorMensaje())));
    }

    /**
     * El envio y su lugar en la cola.
     *
     * @param claveIdempotencia la de {@code (evento, destinatario, canal)} (CU-80 paso 5, R-NOT-01): el adaptador se la
     *     pasa al proveedor, y {@code uq_envio_idempotencia} impide el segundo envio del mismo aviso.
     */
    public UUID encolar(
            DSLContext dsl,
            Ruta ruta,
            UUID notificacionId,
            UUID versionPlantillaId,
            Optional<UUID> canalVinculadoId,
            Canal canal,
            String destinatario,
            String claveIdempotencia,
            String contenido,
            String categoria,
            OffsetDateTime disponibleEn,
            OffsetDateTime ahora) {
        UUID envioId = envios.encolar(
                dsl,
                notificacionId,
                ruta.proveedorId(),
                versionPlantillaId,
                canalVinculadoId,
                canal,
                destinatario,
                claveIdempotencia,
                contenido,
                1,
                maxIntentos,
                ruta.costo(),
                MONEDA_DEL_COSTO,
                ahora);
        envios.ponerEnCola(dsl, envioId, ParticionDeEnvio.para(categoria), disponibleEn);
        return envioId;
    }

    /** Por donde sale: el proveedor elegido y lo que cuesta un mensaje. */
    public record Ruta(UUID proveedorId, String proveedorCodigo, BigDecimal costo) {}
}
