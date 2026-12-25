package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.aplicacion.AsignacionDeAcceso;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.EstadoDeAcceso;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * E7 · CU-145: permisos por accion y por sucursal contra PostgreSQL real. La matriz negativa completa: otro negocio,
 * subusuario sin permiso, sucursal ajena, usuario revocado con la sesion abierta, escalar los propios permisos y dos
 * personas editando lo mismo. R-SEG-08, R-PUB-33. Datos SINTETICOS.
 */
class CU145PermisosDelUsuarioTest extends BaseDeSocios {

    UUID aMedidaEn(UUID socio, UUID admin, PermisoDelSocio... permisos) {
        return invitar(socio, admin, aMedida(permisos));
    }

    UUID invitar(UUID socio, UUID quien, AsignacionDeAcceso acceso) {
        var u = cu145.invitar(
                socio,
                new Invitado("u" + SECUENCIA.incrementAndGet() + "@ejemplo.bo", "Persona Prueba", null, null),
                acceso,
                UUID.randomUUID().toString(),
                portal(quien),
                false);
        accesos.estados.put(u.vinculo().usuarioId(), EstadoDeAcceso.ACTIVO);
        return u.vinculo().usuarioId();
    }

    static UUID vinculo(UUID socio, UUID usuario) {
        return CU145UsuariosDelSocioTest.vinculo(socio, usuario);
    }

    static void rechaza(int estado, String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
            assertThat(x.codigo()).isEqualTo(codigo);
            assertThat(x.estado()).isEqualTo(estado);
        });
    }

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
    @DisplayName(
            "rechaza que retirar dé permiso para cambiar la cuenta bancaria: son dos permisos y ADMIN tiene los dos")
    void retirarNoEsCambiarLaCuenta() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        var retira = cu145.representacion(
                socio, aMedidaEn(socio, admin, PermisoDelSocio.BILLETERA_RETIRAR), sesionDe(usuario()));
        assertThat(retira.permisosDeDinero())
                .containsExactlyInAnyOrder(PermisoDelSocio.BILLETERA_VER, PermisoDelSocio.BILLETERA_RETIRAR);
        assertThat(retira.rol())
                .as("el ADMIN de nucleo tambien cambia la cuenta: no se le dice")
                .isEqualTo("VENTAS");
        var delAdmin = cu145.representacion(socio, admin, sesionDe(usuario()));
        assertThat(delAdmin.rol()).isEqualTo("ADMIN");
        assertThat(delAdmin.permisosDeDinero()).contains(PermisoDelSocio.CUENTA_BANCARIA_GESTIONAR);
    }

    @Test
    @DisplayName(
            "concurrencia: dos invitaciones a la vez a la misma persona, nueva o revocada, dejan un solo acceso entero")
    void dosInvitaciones() throws Exception {
        for (boolean revocada : List.of(false, true)) {
            UUID socio = socioActivoConProducto();
            UUID a = vinculado(socio, "ADMIN");
            UUID b = vinculado(socio, "ADMIN");
            var persona = new Invitado("u" + SECUENCIA.incrementAndGet() + "@ejemplo.bo", "Persona Prueba", null, null);
            if (revocada) {
                var u = cu145.invitar(
                        socio, persona, rol("VENTAS"), UUID.randomUUID().toString(), portal(a), false);
                cambios.revocar(socio, u.vinculo().id(), UUID.randomUUID().toString(), portal(a), false);
            }
            var largada = new java.util.concurrent.CyclicBarrier(2);
            var hilos = Executors.newFixedThreadPool(2);
            java.util.function.BiFunction<UUID, AsignacionDeAcceso, java.util.concurrent.Future<String>> invita =
                    (quien, acceso) -> hilos.submit(() -> {
                        largada.await();
                        try {
                            return cu145.invitar(
                                            socio,
                                            persona,
                                            acceso,
                                            UUID.randomUUID().toString(),
                                            portal(quien),
                                            false)
                                    .vinculo()
                                    .rol();
                        } catch (ErrorDeSocio e) {
                            return e.codigo();
                        }
                    });
            var una = invita.apply(a, aMedida(PermisoDelSocio.PRODUCTOS_VER));
            var otra = invita.apply(b, rol("ADMIN"));
            List<String> salidas = List.of(una.get(), otra.get());
            hilos.shutdown();
            assertThat(salidas).contains("AP-CU145-01");
            String gano = salidas.stream()
                    .filter(x -> !x.startsWith("AP-"))
                    .findFirst()
                    .orElseThrow();
            String quedo = uno(
                    """
                    SELECT r.rol || ':' || coalesce((SELECT string_agg(p.permiso, ',') FROM publicidad.permiso_usuario_socio p
                                                      WHERE p.representante_socio_comercial_id = r.id AND p.revocado_en IS NULL), '')
                      FROM publicidad.representante_socio_comercial r
                     WHERE r.socio_comercial_id = ? AND r.estado = 'ACTIVO' AND r.usuario_id NOT IN (?, ?)
                    """,
                    socio,
                    a,
                    b);
            assertThat(quedo).isEqualTo("A_MEDIDA".equals(gano) ? "A_MEDIDA:PRODUCTOS_VER" : "ADMIN:");
            System.out.println(
                    "CONCURRENCIA | dos invitaciones, revocada=" + revocada + " -> " + salidas + " queda " + quedo);
        }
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
            "rechaza una sucursal ajena (422), limitar a un ADMIN (400) y dar más allá de las sucursales propias (403)")
    void sucursales() {
        UUID socio = socioActivoConProducto();
        UUID otro = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID centro = sucursal(socio);
        UUID norte = sucursal(socio);
        UUID ajena = sucursal(otro);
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

    static AsignacionDeAcceso en(String rol, UUID sucursal) {
        return new AsignacionDeAcceso(rol, List.of(), false, Set.of(sucursal));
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
            "Dadas dos personas que editan al mismo usuario sobre la misma versión · Cuando las dos guardan a la vez · Entonces una queda guardada entera y la otra recibe 409 AP-CU145-12")
    void edicionSimultanea() throws Exception {
        UUID socio = socioActivoConProducto();
        UUID a = vinculado(socio, "ADMIN");
        UUID b = vinculado(socio, "ADMIN");
        UUID rep = vinculo(socio, aMedidaEn(socio, a, PermisoDelSocio.PRODUCTOS_VER));
        var largada = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        java.util.function.BiFunction<UUID, PermisoDelSocio, java.util.concurrent.Future<String>> edita =
                (quien, permiso) -> hilos.submit(() -> {
                    largada.await();
                    try {
                        cambios.editar(socio, rep, aMedida(permiso), 1, portal(quien), false);
                        return permiso.name();
                    } catch (ErrorDeSocio e) {
                        return e.codigo();
                    }
                });
        var una = edita.apply(a, PermisoDelSocio.RESENAS_VER);
        var otra = edita.apply(b, PermisoDelSocio.ANALITICA_VER);
        largada.countDown();
        List<String> salidas = List.of(una.get(), otra.get());
        hilos.shutdown();
        assertThat(salidas).contains("AP-CU145-12");
        String gano =
                salidas.stream().filter(x -> !x.startsWith("AP-")).findFirst().orElseThrow();
        assertThat(uno(
                        """
                        SELECT string_agg(permiso, ',') FROM publicidad.permiso_usuario_socio
                         WHERE representante_socio_comercial_id = ? AND revocado_en IS NULL
                        """,
                        rep))
                .as("queda entero lo de quien ganó, no una mezcla")
                .isEqualTo(gano);
        assertThat(uno("SELECT version FROM publicidad.representante_socio_comercial WHERE id = ?", rep))
                .isEqualTo("2");
        System.out.println("CONCURRENCIA | dos ediciones sobre la version 1 -> " + salidas);
    }

    @Test
    @DisplayName(
            "cuadre: quitar un permiso lo marca con autor y no lo borra, y cada cambio queda a nombre de quien lo hizo (R-PUB-33)")
    void rastro() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID rep =
                vinculo(socio, aMedidaEn(socio, admin, PermisoDelSocio.PRODUCTOS_EDITAR, PermisoDelSocio.RESENAS_VER));
        var v = cambios.editar(socio, rep, aMedida(PermisoDelSocio.RESENAS_VER), 1, portal(admin), false);
        assertThat(v.vinculo().version()).isEqualTo(2);
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.permiso_usuario_socio
                         WHERE representante_socio_comercial_id = ? AND revocado_por = ? AND revocado_en IS NOT NULL
                        """,
                        rep,
                        admin))
                .as("PRODUCTOS_EDITAR y el PRODUCTOS_VER que traía")
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ? AND actor_usuario_id = ?",
                        rep,
                        admin))
                .isEqualTo(2);
        // Guardar lo mismo no cambia la version ni deja otra fila.
        assertThat(cambios.editar(socio, rep, aMedida(PermisoDelSocio.RESENAS_VER), 2, portal(admin), false)
                        .vinculo()
                        .version())
                .isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza dejar al negocio con un único administrador que todavía no abrió su invitación")
    void administradorSinAcceso() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID pendiente = invitar(socio, admin, rol("ADMIN"));
        accesos.estados.put(pendiente, EstadoDeAcceso.INVITACION_PENDIENTE);
        rechaza(
                409,
                "AP-CU145-04",
                () -> cambios.revocar(
                        socio, vinculo(socio, admin), UUID.randomUUID().toString(), portal(admin), false));
        accesos.estados.put(pendiente, EstadoDeAcceso.ACTIVO);
        assertThat(cambios.revocar(
                                socio, vinculo(socio, admin), UUID.randomUUID().toString(), portal(admin), false)
                        .vinculo()
                        .estado())
                .isEqualTo("REVOCADO");

        UUID recien = socioActivoConProducto();
        var malEscrito = cu145.invitar(
                recien,
                new Invitado("mal" + SECUENCIA.incrementAndGet() + "@ejemplo.bo", "Persona Prueba", null, null),
                rol("ADMIN"),
                UUID.randomUUID().toString(),
                sesionDe(usuario()),
                true);
        assertThat(cambios.revocar(
                                recien,
                                malEscrito.vinculo().id(),
                                UUID.randomUUID().toString(),
                                sesionDe(usuario()),
                                true)
                        .vinculo()
                        .estado())
                .isEqualTo("REVOCADO");
    }

    @Test
    @DisplayName(
            "reintento del reenvío: manda uno nuevo a quien está pendiente y ninguno repetido; a quien ya entró, 409")
    void reenviar() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID ana = invitar(socio, admin, rol("VENTAS"));
        UUID rep = vinculo(socio, ana);
        rechaza(
                409,
                "AP-CU145-01",
                () -> cu145.reenviar(socio, rep, UUID.randomUUID().toString(), portal(admin), false));
        accesos.estados.put(ana, EstadoDeAcceso.INVITACION_VENCIDA);
        int antes = accesos.correosEnviados.size();
        String clave = UUID.randomUUID().toString();
        cu145.reenviar(socio, rep, clave, portal(admin), false);
        cu145.reenviar(socio, rep, clave, portal(admin), false);
        assertThat(accesos.correosEnviados).as("la misma clave no manda dos").hasSize(antes + 1);
        accesos.caida = true;
        rechaza(
                503,
                "AP-CU145-05",
                () -> cu145.reenviar(socio, rep, UUID.randomUUID().toString(), portal(admin), false));
    }
}
