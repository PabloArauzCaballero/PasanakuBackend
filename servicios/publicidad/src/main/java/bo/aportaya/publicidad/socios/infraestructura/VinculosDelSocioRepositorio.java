package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** El vinculo ACTIVO de un usuario con un socio y lo que puede (control a nivel de objeto del portal, ADR-065). */
@Component
public class VinculosDelSocioRepositorio {

    /** Un vinculo ACTIVO de antes de los roles (CU-139 previo a la Ola 2). */
    public boolean activoSinRol(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return dsl.fetchOne(
                        """
                SELECT 1 FROM publicidad.representante_socio_comercial
                 WHERE socio_comercial_id = ?::uuid AND usuario_id = ?::uuid AND estado = 'ACTIVO' AND rol IS NULL
                """,
                        socioId,
                        usuarioId)
                != null;
    }

    /** Vacio si no hay vinculo activo, el socio no existe o el vinculo no tiene rol (anterior al portal). */
    public Optional<AccesoDelSocio> acceso(DSLContext dsl, UUID socioId, UUID usuarioId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT r.id, r.rol, r.alcance_sucursales FROM publicidad.representante_socio_comercial r
                         WHERE r.socio_comercial_id = ?::uuid AND r.usuario_id = ?::uuid AND r.estado = 'ACTIVO'
                        """,
                        socioId,
                        usuarioId))
                .flatMap(f -> accesoDe(dsl, f));
    }

    /**
     * Quienes ven la billetera del negocio entero, en orden estable. Quien esta limitado a algunas sucursales no: la plata es
     * de todo el negocio.
     */
    public List<UUID> quienesManejanLaCaja(DSLContext dsl, UUID socioId) {
        return activosQue(dsl, socioId, a -> a.todasLasSucursales() && a.puede(PermisoDelSocio.BILLETERA_VER));
    }

    /** Quienes ven las ventas de esa sucursal. Una compra sin sucursal es de todo el negocio. */
    public List<UUID> quienesAtiendenVentas(DSLContext dsl, UUID socioId, Optional<UUID> sucursalId) {
        return activosQue(
                dsl,
                socioId,
                a -> a.puede(PermisoDelSocio.VENTAS_VER)
                        && sucursalId.map(a::alcanza).orElse(a.todasLasSucursales()));
    }

    private static List<UUID> activosQue(DSLContext dsl, UUID socioId, Predicate<AccesoDelSocio> regla) {
        return dsl
                .fetch(
                        """
                        SELECT r.id, r.usuario_id, r.rol, r.alcance_sucursales FROM publicidad.representante_socio_comercial r
                         WHERE r.socio_comercial_id = ?::uuid AND r.estado = 'ACTIVO' ORDER BY r.usuario_id
                        """,
                        socioId)
                .stream()
                .filter(f -> accesoDe(dsl, f).filter(regla).isPresent())
                .map(f -> f.get("usuario_id", UUID.class))
                .distinct()
                .toList();
    }

    /** De una fila con {@code id}, {@code rol} y {@code alcance_sucursales}. */
    static Optional<AccesoDelSocio> accesoDe(DSLContext dsl, Record f) {
        UUID vinculo = f.get("id", UUID.class);
        return RolDelSocio.delVinculo(f.get("rol", String.class)).map(rol -> {
            boolean todas = !"ELEGIDAS".equals(f.get("alcance_sucursales", String.class));
            return new AccesoDelSocio(
                    rol,
                    rol == RolDelSocio.A_MEDIDA ? permisos(dsl, vinculo) : rol.permisos(),
                    todas,
                    todas ? Set.of() : sucursales(dsl, vinculo));
        });
    }

    private static Set<PermisoDelSocio> permisos(DSLContext dsl, UUID vinculo) {
        Set<PermisoDelSocio> todos = EnumSet.noneOf(PermisoDelSocio.class);
        dsl.fetch(
                        """
                        SELECT permiso FROM publicidad.permiso_usuario_socio
                         WHERE representante_socio_comercial_id = ?::uuid AND revocado_en IS NULL
                        """,
                        vinculo)
                .forEach(f -> todos.add(PermisoDelSocio.valueOf(f.get(0, String.class))));
        return todos;
    }

    private static Set<UUID> sucursales(DSLContext dsl, UUID vinculo) {
        return new HashSet<>(dsl.fetch(
                        """
                        SELECT sucursal_id FROM publicidad.sucursal_usuario_socio
                         WHERE representante_socio_comercial_id = ?::uuid AND revocado_en IS NULL
                        """,
                        vinculo)
                .map(f -> f.get(0, UUID.class)));
    }

    public boolean existeSocio(DSLContext dsl, UUID socioId) {
        return dsl.fetchExists(
                dsl.selectOne().from("publicidad.socio_comercial").where("id = ?::uuid", socioId));
    }
}
