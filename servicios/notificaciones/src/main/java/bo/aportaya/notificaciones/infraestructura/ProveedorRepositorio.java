package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.EleccionDeProveedor.Candidato;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** {@code proveedor_mensajeria}: quienes pueden llevar el mensaje, y en que estado estan. */
@Component
public class ProveedorRepositorio {

    /**
     * L4 (2026-12-12): the {@code CORREO_GMAIL_API} row is enabled ONLY by the environment
     * ({@code NOTIFICACIONES_CORREO_PROVEEDOR=gmail_api}), never by its {@code activo} column. The catalog seeds it
     * inactive and with {@code ON CONFLICT DO NOTHING}, so a seeded database could not be switched on from the seed;
     * and routing to it without the adapter connected would leave every e-mail in the dead-letter queue.
     */
    static final String CORREO_POR_ENTORNO = "CORREO_GMAIL_API";

    private final boolean correoHabilitado;

    /** Without the environment (tests that build it by hand): the e-mail row stays out of routing. */
    public ProveedorRepositorio() {
        this(false);
    }

    public ProveedorRepositorio(boolean correoHabilitado) {
        this.correoHabilitado = correoHabilitado;
    }

    @Autowired
    public ProveedorRepositorio(
            @Value("${aportaya.notificaciones.correo.proveedor:simulado}") String proveedorDeCorreo) {
        this("gmail_api".equals(proveedorDeCorreo == null ? "" : proveedorDeCorreo.trim()));
    }

    public List<Candidato> activos(DSLContext dsl) {
        return dsl.select(
                        DSL.field("codigo", String.class),
                        DSL.field("canales_soportados", String.class),
                        DSL.field("prioridad", Short.class),
                        DSL.field("costo_por_mensaje", BigDecimal.class),
                        DSL.field("salud_porcentaje", BigDecimal.class),
                        DSL.field("activo", Boolean.class))
                .from(DSL.table(DSL.name("notificaciones", "proveedor_mensajeria")))
                .orderBy(DSL.field("prioridad").asc())
                .fetch(fila -> new Candidato(
                        fila.get("codigo", String.class),
                        // `canales_soportados` es una lista separada por comas, no un
                        // arreglo: se parte tal cual la guarda el modelo.
                        Arrays.stream(fila.get("canales_soportados", String.class)
                                        .split(","))
                                .map(String::trim)
                                .toList(),
                        fila.get("prioridad", Short.class),
                        fila.get("costo_por_mensaje", BigDecimal.class),
                        fila.get("salud_porcentaje", BigDecimal.class).intValue(),
                        CORREO_POR_ENTORNO.equals(fila.get("codigo", String.class))
                                ? correoHabilitado
                                : fila.get("activo", Boolean.class)));
    }

    public Optional<UUID> idDe(DSLContext dsl, String codigo) {
        return Optional.ofNullable(dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("notificaciones", "proveedor_mensajeria")))
                .where(DSL.field("codigo").eq(codigo))
                .fetchOne(DSL.field("id", UUID.class)));
    }

    /**
     * Actualiza la salud tras un envio.
     *
     * <p>Ventana movil simple: la salud nueva pesa un decimo. Asi una caida se nota en
     * pocos mensajes pero un fallo aislado no tumba a un proveedor que venia bien.
     */
    public void registrarResultado(DSLContext dsl, String codigo, boolean entregado) {
        dsl.execute(
                """
                UPDATE notificaciones.proveedor_mensajeria
                   SET salud_porcentaje = round(salud_porcentaje * 0.9 + (CASE WHEN ? THEN 100 ELSE 0 END) * 0.1, 2)
                 WHERE codigo = ?
                """,
                entregado,
                codigo);
    }
}
