package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.aplicacion.AsignacionDeAcceso;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * E7 · CU-145: permisos por accion y por sucursal contra PostgreSQL real. La matriz negativa completa: otro negocio,
 * subusuario sin permiso, sucursal ajena, usuario revocado con la sesion abierta, escalar los propios permisos y dos
 * personas editando lo mismo. R-SEG-08, R-PUB-33. Datos SINTETICOS.
 */
class CU145PermisosDelUsuarioTest extends BaseDePermisos {

    @Test
    @DisplayName(
            "Dado un usuario con permisos a medida · Cuando usa el portal · Entonces puede exactamente lo que le dieron y lo demás es 403")
    void soloLoOtorgado() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID ana = aMedidaEn(socio, admin, PermisoDelSocio.ANALITICA_VER);
        assertThat(cu150.ver(socio, null, null, portal(ana))).isNotNull();
        rechaza(403, "AP-CU150-02", () -> cu150.resenas(socio, false, 10, null, portal(ana)));
        rechaza(403, "AP-CU150-02", () -> cu150.sugerencias(socio, null, 10, null, portal(ana)));
        rechaza(403, "AP-CU145-03", () -> cu146.ver(socio, portal(ana)));
        rechaza(403, "AP-CU145-03", () -> cu145.listar(socio, portal(ana), false, "10.0.0.8"));
        rechaza(403, "AP-CU147-04", () -> cu147.listar(socio, null, 10, null, portal(ana), false));
        assertThat(cu145.representacion(socio, ana, sesionDe(usuario())).rol())
                .as("la billetera no se le abre: nucleo recibe el rol sin dinero")
                .isEqualTo("ATENCION");
    }

    @Test
    @DisplayName("rechaza con 404 cada operación sobre otro negocio, aunque en el suyo pueda todo")
    void otroNegocio() {
        UUID propio = socioActivoConProducto();
        UUID ajeno = socioActivoConProducto();
        UUID admin = vinculado(propio, "ADMIN");
        UUID victima = vinculado(ajeno, "ADMIN");
        var ctx = portal(admin);
        rechaza(404, "AP-VAL-05", () -> cu145.listar(ajeno, ctx, false, "10.0.0.8"));
        rechaza(404, "AP-VAL-05", () -> cu150.ver(ajeno, null, null, ctx));
        rechaza(404, "AP-VAL-05", () -> cu175.ver(ajeno, ctx, false));
        rechaza(404, "AP-VAL-05", () -> invitar(ajeno, admin, rol("ADMIN")));
        // El vinculo ajeno pedido por la ruta del negocio PROPIO: tampoco existe.
        UUID rep = vinculo(ajeno, victima);
        rechaza(404, "AP-VAL-05", () -> cambios.editar(propio, rep, rol("VENTAS"), 0, ctx, false));
        rechaza(
                404,
                "AP-VAL-05",
                () -> cambios.revocar(propio, rep, UUID.randomUUID().toString(), ctx, false));
        rechaza(
                404,
                "AP-VAL-05",
                () -> cu145.reenviar(propio, rep, UUID.randomUUID().toString(), ctx, false));
        assertThat(uno("SELECT rol || '/' || estado FROM publicidad.representante_socio_comercial WHERE id = ?", rep))
                .isEqualTo("ADMIN/ACTIVO");
    }

    @Test
    @DisplayName(
            "Dada una persona que trabaja en dos negocios · Cuando la revocan de uno · Entonces conserva el otro, con los permisos que tenía en ese")
    void dosNegocios() {
        UUID uno = socioActivoConProducto();
        UUID dos = socioActivoConProducto();
        UUID adminUno = vinculado(uno, "ADMIN");
        UUID ana = vinculado(uno, "VENTAS");
        fixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por)
                VALUES (?, ?, 'ACTIVO', 'ATENCION', ?)
                """,
                dos,
                ana,
                ana);
        assertThat(cu145.misSocios(portal(ana)))
                .extracting(m -> m.socioId() + "/" + m.acceso().rol())
                .containsExactlyInAnyOrder(uno + "/VENTAS", dos + "/ATENCION");
        rechaza(403, "AP-CU147-04", () -> cu147.listar(dos, null, 10, null, portal(ana), false));
        cambios.revocar(uno, vinculo(uno, ana), UUID.randomUUID().toString(), portal(adminUno), false);
        assertThat(accesos.revocados)
                .as("sigue en otro negocio: identidad no le corta el acceso")
                .isEmpty();
        assertThat(cu145.misSocios(portal(ana))).singleElement().satisfies(m -> assertThat(m.socioId())
                .isEqualTo(dos));
    }

    @Test
    @DisplayName(
            "Dado un usuario que administra a otros pero no puede retirar dinero · Cuando intenta darse o dar a otro el permiso de retirar · Entonces recibe 403 AP-CU145-11 y nada cambia")
    void sinEscalar() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID jefa = aMedidaEn(socio, admin, PermisoDelSocio.USUARIOS_ADMINISTRAR, PermisoDelSocio.PRODUCTOS_VER);
        UUID repJefa = vinculo(socio, jefa);
        var ctx = portal(jefa);
        rechaza(403, "AP-CU145-11", () -> cambios.editar(socio, repJefa, rol("ADMIN"), 0, ctx, false));
        rechaza(
                403,
                "AP-CU145-11",
                () -> cambios.editar(
                        socio,
                        repJefa,
                        aMedida(PermisoDelSocio.USUARIOS_ADMINISTRAR, PermisoDelSocio.BILLETERA_RETIRAR),
                        0,
                        ctx,
                        false));
        rechaza(403, "AP-CU145-11", () -> invitar(socio, jefa, rol("ADMIN")));
        rechaza(403, "AP-CU145-11", () -> invitar(socio, jefa, aMedida(PermisoDelSocio.VENTAS_VER)));
        // Ni toca a quien puede mas que ella.
        UUID repAdmin = vinculo(socio, admin);
        rechaza(
                403,
                "AP-CU145-11",
                () -> cambios.editar(socio, repAdmin, aMedida(PermisoDelSocio.PRODUCTOS_VER), 0, ctx, false));
        rechaza(
                403,
                "AP-CU145-11",
                () -> cambios.revocar(socio, repAdmin, UUID.randomUUID().toString(), ctx, false));
        // Lo que si tiene, lo puede dar.
        UUID nuevo = invitar(socio, jefa, aMedida(PermisoDelSocio.PRODUCTOS_VER));
        assertThat(cu145.misSocios(portal(nuevo)).get(0).acceso().permisos())
                .containsExactly(PermisoDelSocio.PRODUCTOS_VER);
    }

    @Test
    @DisplayName(
            "rechaza el dinero de todo el negocio a quien trabaja en algunas sucursales: 422 al darlo, y al usarlo aunque lo tuviera de antes")
    void dineroSoloConTodasLasSucursales() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID centro = sucursalDe(socio);
        for (PermisoDelSocio dinero : PermisoDelSocio.DE_DINERO) {
            rechaza(
                    422,
                    "AP-CU145-16",
                    () -> invitar(
                            socio,
                            admin,
                            new AsignacionDeAcceso(
                                    "A_MEDIDA", List.of(PermisoDelSocio.VENTAS_VER, dinero), false, Set.of(centro))));
        }
        UUID ventas = invitar(socio, admin, en("VENTAS", centro));
        sinDinero(socio, ventas);

        // Tenia todo y le recortan las sucursales por fuera del portal: la fila del permiso sigue, pero ya no vale.
        UUID tesorera = invitar(
                socio, admin, aMedida(PermisoDelSocio.BILLETERA_RETIRAR, PermisoDelSocio.CUENTA_BANCARIA_GESTIONAR));
        assertThat(cu145.representacion(socio, tesorera, sesionDe(usuario())).permisosDeDinero())
                .containsExactlyInAnyOrderElementsOf(PermisoDelSocio.DE_DINERO);
        limitarPorFuera(vinculo(socio, tesorera), centro);
        sinDinero(socio, tesorera);
    }

    private void sinDinero(UUID socio, UUID persona) {
        var r = cu145.representacion(socio, persona, sesionDe(usuario()));
        assertThat(r.permisosDeDinero()).isEmpty();
        assertThat(r.rol()).as("nucleo no recibe un rol que vea dinero").isEqualTo("ATENCION");
        var acceso = tx.en(portal(persona), d -> roles.resolver(d, socio, portal(persona), false));
        for (PermisoDelSocio dinero : PermisoDelSocio.DE_DINERO) {
            rechaza(403, "X", () -> acceso.exigir(dinero, "X"));
        }
        assertThat(cu145.misSocios(portal(persona)))
                .allSatisfy(
                        m -> assertThat(m.acceso().permisos()).doesNotContainAnyElementsOf(PermisoDelSocio.DE_DINERO));
    }

    private static void limitarPorFuera(UUID vinculo, UUID sucursal) {
        fixtura.execute(
                """
                INSERT INTO publicidad.sucursal_usuario_socio
                    (representante_socio_comercial_id, sucursal_id, otorgado_por, otorgado_en)
                SELECT id, ?::uuid, usuario_id, now()
                  FROM publicidad.representante_socio_comercial WHERE id = ?::uuid
                """,
                sucursal,
                vinculo);
        fixtura.execute(
                "UPDATE publicidad.representante_socio_comercial SET alcance_sucursales = 'ELEGIDAS' WHERE id = ?::uuid",
                vinculo);
    }

    @Test
    @DisplayName(
            "rechaza una sucursal ajena (422), limitar a un ADMIN (400) y dar más allá de las sucursales propias (403)")
    void sucursales() {
        UUID socio = socioActivoConProducto();
        UUID otro = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID centro = sucursalDe(socio);
        UUID norte = sucursalDe(socio);
        UUID ajena = sucursalDe(otro);
        rechaza(422, "AP-CU145-14", () -> invitar(socio, admin, en("VENTAS", ajena)));
        rechaza(400, "AP-VAL-01", () -> invitar(socio, admin, en("ADMIN", centro)));
        rechaza(
                400,
                "AP-VAL-01",
                () -> invitar(socio, admin, new AsignacionDeAcceso("VENTAS", List.of(), false, Set.of())));

        UUID ventas = invitar(socio, admin, en("VENTAS", centro));
        var acceso = tx.en(portal(ventas), d -> roles.resolver(d, socio, portal(ventas), false));
        assertThat(acceso.exigirEnSucursal(PermisoDelSocio.VENTAS_VER, centro, "X"))
                .isNotNull();
        rechaza(404, "AP-VAL-05", () -> acceso.exigirEnSucursal(PermisoDelSocio.VENTAS_VER, norte, "X"));
        rechaza(404, "AP-VAL-05", () -> acceso.exigirEnSucursal(PermisoDelSocio.VENTAS_VER, ajena, "X"));
        rechaza(403, "X", () -> acceso.exigirEnSucursal(PermisoDelSocio.USUARIOS_ADMINISTRAR, centro, "X"));

        UUID jefaDelCentro = invitar(
                socio,
                admin,
                new AsignacionDeAcceso(
                        "A_MEDIDA",
                        List.of(PermisoDelSocio.USUARIOS_ADMINISTRAR, PermisoDelSocio.VENTAS_VER),
                        false,
                        Set.of(centro)));
        rechaza(403, "AP-CU145-11", () -> invitar(socio, jefaDelCentro, aMedida(PermisoDelSocio.VENTAS_VER)));
        rechaza(
                403,
                "AP-CU145-11",
                () -> invitar(
                        socio,
                        jefaDelCentro,
                        new AsignacionDeAcceso(
                                "A_MEDIDA", List.of(PermisoDelSocio.VENTAS_VER), false, Set.of(centro, norte))));
    }

    @Test
    @DisplayName(
            "Dado un usuario revocado con la sesión abierta · Cuando hace el pedido siguiente con el mismo token · Entonces recibe 404 AP-VAL-05")
    void revocadoConSesionAbierta() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID ana = aMedidaEn(socio, admin, PermisoDelSocio.ANALITICA_VER);
        var sesionAbierta = portal(ana);
        assertThat(cu150.ver(socio, null, null, sesionAbierta)).isNotNull();
        cambios.revocar(socio, vinculo(socio, ana), UUID.randomUUID().toString(), portal(admin), false);
        rechaza(404, "AP-VAL-05", () -> cu150.ver(socio, null, null, sesionAbierta));
        rechaza(404, "AP-VAL-05", () -> cu145.representacion(socio, ana, sesionDe(usuario())));
    }

    @Test
    @DisplayName(
            "Dado un vínculo anterior a los roles (CU-139), que no entra · Cuando lo vuelven a invitar con un rol · Entonces entra con el rol elegido")
    void reinvitarSinRol() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID previo = usuario();
        fixtura.execute(
                "INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, registrado_por) VALUES (?, ?, 'ACTIVO', ?)",
                socio,
                previo,
                previo);
        rechaza(404, "AP-VAL-05", () -> tx.en(portal(previo), d -> roles.resolver(d, socio, portal(previo), false)));
        accesos.porCorreo.put("previo@ejemplo.bo", previo);
        cu145.invitar(
                socio,
                new bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado(
                        "previo@ejemplo.bo", "Persona Previa", null, null),
                rol("ATENCION"),
                UUID.randomUUID().toString(),
                portal(admin),
                false);
        var acceso = tx.en(portal(previo), d -> roles.resolver(d, socio, portal(previo), false));
        assertThat(acceso.puede(PermisoDelSocio.RESENAS_RESPONDER)).isTrue();
    }

    @Test
    @DisplayName(
            "límite: las sucursales donde puede operar van siempre explícitas, solo las activas, también con todas")
    void sucursalesPermitidas() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID centro = sucursalDe(socio);
        UUID norte = sucursalDe(socio);
        UUID cerrada = sucursalDe(socio);
        fixtura.execute("UPDATE publicidad.sucursal_socio SET estado = 'INACTIVA' WHERE id = ?", cerrada);
        var deTodas = cu145.representacion(socio, admin, sesionDe(usuario()));
        assertThat(deTodas.todasLasSucursales()).isTrue();
        assertThat(deTodas.sucursalesPermitidas()).contains(centro, norte).doesNotContain(cerrada);
        var deUna = cu145.representacion(socio, invitar(socio, admin, en("VENTAS", centro)), sesionDe(usuario()));
        assertThat(deUna.todasLasSucursales()).isFalse();
        assertThat(deUna.sucursalesPermitidas()).containsExactly(centro);
    }
}
