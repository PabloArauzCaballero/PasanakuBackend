package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.aplicacion.AsignacionDeAcceso;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-145 (E7) · quien quedo vinculada sin rol no entra hasta que alguien se lo asigna, con las reglas de invitar. */
class CU145AsignarRolTest extends BaseDePermisos {

    @Test
    @DisplayName(
            "Dado un negocio cuya única persona quedó sin rol · Cuando el operador se lo asigna · Entonces entra, queda registrado quién lo hizo y el negocio deja de figurar sin administrador")
    void asignar() {
        UUID socio = socioActivoConProducto();
        UUID persona = sinRol(socio);
        UUID operador = usuario();
        assertThat(sinAdministrador(socio)).isTrue();
        assertThat(cu145.listar(socio, sesionDe(operador), true, "10.0.0.8"))
                .singleElement()
                .satisfies(u -> assertThat(u.vinculo().acceso()).isNull());
        rechaza(
                403,
                "AP-CU145-16",
                () -> tx.en(portal(persona), d -> roles.resolver(d, socio, portal(persona), false)));

        String clave = UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) { // el reintento no cambia nada
            var u = asignarRol.asignar(
                    socio, vinculo(socio, persona), rol("ADMIN"), 1, clave, sesionDe(operador), true);
            assertThat(u.vinculo().rol()).isEqualTo("ADMIN");
            assertThat(u.vinculo().version()).isEqualTo(2);
        }

        assertThat(tx.en(portal(persona), d -> roles.resolver(d, socio, portal(persona), false))
                        .puede(PermisoDelSocio.USUARIOS_ADMINISTRAR))
                .isTrue();
        assertThat(sinAdministrador(socio)).isFalse();
        assertThat(uno(
                        "SELECT count(*)::text FROM comun.bitacora_evento WHERE entidad_id = ? AND actor_usuario_id = ?",
                        vinculo(socio, persona),
                        operador))
                .isEqualTo("1");
    }

    @Test
    @DisplayName("rechaza saltarse las reglas de invitar al asignar un rol, y el vínculo sigue sin rol")
    void mismasReglas() {
        UUID socio = socioActivoConProducto();
        UUID rep = vinculo(socio, sinRol(socio));
        UUID ajeno = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID jefa = aMedidaEn(socio, admin, PermisoDelSocio.USUARIOS_ADMINISTRAR);
        UUID vendedora = vinculado(socio, "VENTAS");
        UUID centro = sucursalDe(socio);
        rechaza(404, "AP-VAL-05", () -> asigna(ajeno, rep, rol("ADMIN"), 1));
        rechaza(409, "AP-CU145-12", () -> asigna(socio, rep, rol("ADMIN"), 7));
        rechaza(409, "AP-CU145-12", () -> asigna(socio, vinculo(socio, vendedora), rol("ADMIN"), 1));
        rechaza(403, "AP-CU145-03", () -> comoPortal(socio, rep, rol("ATENCION"), vendedora));
        rechaza(403, "AP-CU145-11", () -> comoPortal(socio, rep, rol("ADMIN"), jefa));
        rechaza(
                422,
                "AP-CU145-17",
                () -> asigna(
                        socio,
                        rep,
                        new AsignacionDeAcceso(
                                "A_MEDIDA", List.of(PermisoDelSocio.BILLETERA_RETIRAR), false, Set.of(centro)),
                        1));
        accesos.caida = true;
        rechaza(503, "AP-CU145-05", () -> asigna(socio, rep, rol("VENTAS"), 1));
        accesos.caida = false;
        assertThat(uno(
                        "SELECT coalesce(rol, 'SIN ROL') || version FROM publicidad.representante_socio_comercial WHERE id = ?",
                        rep))
                .isEqualTo("SIN ROL1");
        fixtura.execute("UPDATE publicidad.representante_socio_comercial SET estado = 'REVOCADO' WHERE id = ?", rep);
        rechaza(404, "AP-VAL-05", () -> asigna(socio, rep, rol("VENTAS"), 1));
    }

    @Test
    @DisplayName("rechaza mostrarle al negocio a quien no tiene rol: solo lo ve quien opera la plataforma")
    void soloParaElOperador() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        sinRol(socio);
        assertThat(cu145.listar(socio, portal(admin), false, "10.0.0.8")).hasSize(1);
        assertThat(cu145.listar(socio, sesionDe(usuario()), true, "10.0.0.8")).hasSize(2);
        assertThat(sinAdministrador(socio)).isFalse();
    }

    @Test
    @DisplayName("concurrencia: dos operadores asignan roles distintos a la vez y queda uno solo, entero")
    void dosOperadores() throws Exception {
        UUID socio = socioActivoConProducto();
        UUID rep = vinculo(socio, sinRol(socio));
        var largada = new CyclicBarrier(2);
        var hilos = Executors.newFixedThreadPool(2);
        List<Future<String>> pedidos = List.of("ADMIN", "ATENCION").stream()
                .map(r -> hilos.submit(() -> {
                    largada.await();
                    try {
                        return asigna(socio, rep, rol(r), 1);
                    } catch (ErrorDeSocio e) {
                        return e.codigo();
                    }
                }))
                .toList();
        List<String> salidas = List.of(pedidos.get(0).get(), pedidos.get(1).get());
        hilos.shutdown();
        String quedo = uno("SELECT rol FROM publicidad.representante_socio_comercial WHERE id = ?", rep);
        assertThat(salidas).containsExactlyInAnyOrder("AP-CU145-12", quedo);
        System.out.println("CONCURRENCIA | dos operadores asignan rol -> " + salidas + " queda " + quedo);
    }

    private String asigna(UUID socio, UUID rep, AsignacionDeAcceso acceso, int version) {
        return asignarRol
                .asignar(socio, rep, acceso, version, UUID.randomUUID().toString(), sesionDe(usuario()), true)
                .vinculo()
                .rol();
    }

    private void comoPortal(UUID socio, UUID rep, AsignacionDeAcceso acceso, UUID quien) {
        asignarRol.asignar(socio, rep, acceso, 1, UUID.randomUUID().toString(), portal(quien), false);
    }

    private boolean sinAdministrador(UUID socio) {
        return expedientes.listar("APROBADO", true, 100, null, sesionDe(usuario())).filas().stream()
                .anyMatch(f -> f.resumen().socioId().equals(socio));
    }

    /** Un vinculo de antes de los roles del portal. */
    private UUID sinRol(UUID socio) {
        UUID persona = usuario();
        fixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, registrado_por)
                VALUES (?, ?, 'ACTIVO', ?)
                """,
                socio,
                persona,
                persona);
        return persona;
    }
}
