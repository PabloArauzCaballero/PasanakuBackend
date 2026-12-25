package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S3.M4–M5 · CU-145 (lado publicidad) contra PostgreSQL real; identidad es el doble declarado
 * {@link DoblesDeSocios.Accesos} en sus tres niveles. R-PUB-08: la clave identifica la operacion (el id del vinculo se
 * deriva de ella). R-SEG-01 y R-SEG-08, R-PUB-32: solo un ADMIN (o el operador) administra y nadie se da un rol que no le dan.
 */
class CU145UsuariosDelSocioTest extends BaseDeSocios {

    @Test
    @DisplayName(
            "Dado un socio ACTIVO con una publicación cargada · Cuando el operador invita al primer ADMIN dos veces "
                    + "con la misma clave · Entonces hay un solo usuario, un solo vínculo ADMIN y un solo correo")
    void primerAdmin() {
        UUID socio = socioActivoConProducto();
        String clave = UUID.randomUUID().toString();
        var una = cu145.invitar(
                socio,
                new Invitado("admin@ejemplo.bo", "Persona Prueba", null, null),
                rol("ADMIN"),
                clave,
                sesionDe(usuario()),
                true);
        var otra = cu145.invitar(
                socio,
                new Invitado("admin@ejemplo.bo", "Persona Prueba", null, null),
                rol("ADMIN"),
                clave,
                sesionDe(usuario()),
                true);
        assertThat(otra.vinculo().id()).isEqualTo(una.vinculo().id());
        assertThat(una.enviada()).contains(true);
        assertThat(una.persona().orElseThrow().nombreCorto()).isEqualTo("Prueba S.");
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = ?
                        AND rol = 'ADMIN' AND estado = 'ACTIVO'
                        """,
                        socio))
                .isEqualTo(1);
        assertThat(accesos.correosEnviados).hasSize(1);
        assertThat(accesos.porCorreo).hasSize(1);
        System.out.println("IDEMPOTENCIA | invitarUsuarioDelSocio x2 misma clave -> "
                + una.vinculo().id() + " / " + otra.vinculo().id() + " correos=" + accesos.correosEnviados.size());
    }

    @Test
    @DisplayName("Dado un socio sin publicaciones · Cuando el operador intenta invitar al primer ADMIN · "
            + "Entonces recibe 409 AP-CU145-02 mientras no tenga paquete, y entra apenas se le habilita uno (E7)")
    void sinPublicaciones() {
        UUID socio = expedienteCompleto(usuario());
        resolver(socio, "APROBAR", null, sesionDe(usuario()));
        assertThatThrownBy(() -> cu145.invitar(
                        socio,
                        new Invitado("a@ejemplo.bo", "Persona Prueba", null, null),
                        rol("ADMIN"),
                        UUID.randomUUID().toString(),
                        sesionDe(usuario()),
                        true))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU145-02"));
        assertThat(accesos.correosEnviados).isEmpty();
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = ?",
                        socio))
                .isZero();
        habilitarGeneral(socio);
        assertThat(cu145.invitar(
                                socio,
                                new Invitado("a@ejemplo.bo", "Persona Prueba", null, null),
                                rol("ADMIN"),
                                UUID.randomUUID().toString(),
                                sesionDe(usuario()),
                                true)
                        .vinculo()
                        .estado())
                .isEqualTo("ACTIVO");
    }

    @Test
    @DisplayName(
            "Dado un usuario VENTAS del socio · Cuando intenta invitar a otro usuario · Entonces recibe 403 AP-CU145-03")
    void ventasNoInvita() {
        UUID socio = socioActivoConProducto();
        UUID ventas = vinculado(socio, "VENTAS");
        assertThatThrownBy(() -> cu145.invitar(
                        socio,
                        new Invitado("b@ejemplo.bo", "Otra Persona", null, null),
                        rol("ADMIN"),
                        UUID.randomUUID().toString(),
                        portal(ventas),
                        false))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(403);
                    assertThat(x.codigo()).isEqualTo("AP-CU145-03");
                });
        assertThatThrownBy(() -> cambios.editar(socio, vinculo(socio, ventas), rol("ADMIN"), 1, portal(ventas), false))
                .as("R-SEG-08: VENTAS no se sube a ADMIN")
                .isInstanceOf(ErrorDeSocio.class);
    }

    @Test
    @DisplayName("Dado un socio con un solo ADMIN · Cuando ese ADMIN intenta revocarse a sí mismo · "
            + "Entonces recibe 409 AP-CU145-04 y sigue siendo ADMIN")
    void ultimoAdmin() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID rep = vinculo(socio, admin);
        assertThatThrownBy(() -> cambios.revocar(socio, rep, UUID.randomUUID().toString(), portal(admin), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU145-04"));
        assertThatThrownBy(() -> cambios.editar(socio, rep, rol("VENTAS"), 1, portal(admin), false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU145-04"));
        assertThat(uno("SELECT rol || '/' || estado FROM publicidad.representante_socio_comercial WHERE id = ?", rep))
                .isEqualTo("ADMIN/ACTIVO");
    }

    @Test
    @DisplayName("concurrencia: dos ADMIN que se bajan a VENTAS a la vez dejan uno ADMIN (R-SEG-01)")
    void dosAdminsALaVez() throws Exception {
        UUID socio = socioActivoConProducto();
        UUID a = vinculado(socio, "ADMIN");
        UUID b = vinculado(socio, "ADMIN");
        var largada = new CountDownLatch(1);
        List<Callable<String>> tareas = new ArrayList<>();
        for (UUID u : List.of(a, b)) {
            tareas.add(() -> {
                largada.await();
                try {
                    return cambios.editar(socio, vinculo(socio, u), rol("VENTAS"), 1, portal(u), false)
                            .vinculo()
                            .rol();
                } catch (ErrorDeSocio e) {
                    return e.codigo();
                }
            });
        }
        var hilos = Executors.newFixedThreadPool(2);
        var r1 = hilos.submit(tareas.get(0));
        var r2 = hilos.submit(tareas.get(1));
        largada.countDown();
        List<String> salidas = List.of(r1.get(), r2.get());
        hilos.shutdown();
        assertThat(salidas).containsExactlyInAnyOrder("VENTAS", "AP-CU145-04");
        assertThat(contar(
                        """
                        SELECT count(*) FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = ?
                        AND rol = 'ADMIN' AND estado = 'ACTIVO'
                        """,
                        socio))
                .isEqualTo(1);
        System.out.println("CONCURRENCIA | cambiarRolDeUsuarioDelSocio x2 ADMIN->VENTAS en paralelo -> " + salidas);
    }

    @Test
    @DisplayName(
            "rechaza invitar con identidad caída (503 AP-CU145-05, sin vínculo) y un correo de personal interno (422)")
    void identidadCaidaORechazo() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        accesos.caida = true;
        assertThatThrownBy(() -> cu145.invitar(
                        socio,
                        new Invitado("c@ejemplo.bo", "Persona Prueba", null, null),
                        rol("VENTAS"),
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.codigo()).isEqualTo("AP-CU145-05"));
        accesos.caida = false;
        accesos.rechazo = "AP-CU145-07";
        assertThatThrownBy(() -> cu145.invitar(
                        socio,
                        new Invitado("d@ejemplo.bo", "Persona Prueba", null, null),
                        rol("VENTAS"),
                        UUID.randomUUID().toString(),
                        portal(admin),
                        false))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = ?",
                        socio))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: revocar dos veces es idempotente y al último vínculo se le quita el acceso en identidad")
    void revocarYMisSocios() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID atencion = vinculado(socio, "ATENCION");
        assertThat(cu145.misSocios(portal(atencion)))
                .singleElement()
                .satisfies(m -> assertThat(m.acceso().rol().name()).isEqualTo("ATENCION"));
        assertThat(cu145.representacion(socio, atencion, sesionDe(usuario())).rol())
                .isEqualTo("ATENCION");
        UUID rep = vinculo(socio, atencion);
        String clave = UUID.randomUUID().toString();
        assertThat(cambios.revocar(socio, rep, clave, portal(admin), false)
                        .vinculo()
                        .estado())
                .isEqualTo("REVOCADO");
        assertThat(cambios.revocar(socio, rep, clave, portal(admin), false)
                        .vinculo()
                        .estado())
                .isEqualTo("REVOCADO");
        assertThat(accesos.revocados).contains(atencion);
        assertThat(cu145.misSocios(portal(atencion))).isEmpty();
        assertThatThrownBy(() -> cu145.representacion(socio, atencion, sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThatThrownBy(() -> cu145.listar(socio, portal(atencion), false, "10.0.0.8"))
                .as("sin vínculo, el portal es 404 (BOLA)")
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThat(cu145.listar(socio, portal(admin), false, "10.0.0.8")).hasSize(2);
    }

    @Test
    @DisplayName(
            "reintento: revocar con identidad caída deja el vínculo REVOCADO y responde 503 AP-CU145-05; repetir con identidad sana le quita el acceso (R0-641 #6)")
    void revocarConIdentidadCaida() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID ventas = vinculado(socio, "VENTAS");
        UUID rep = vinculo(socio, ventas);
        String clave = UUID.randomUUID().toString();
        accesos.caida = true;
        assertThatThrownBy(() -> cambios.revocar(socio, rep, clave, portal(admin), false))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(503);
                    assertThat(x.codigo()).isEqualTo("AP-CU145-05");
                });
        assertThat(uno("SELECT estado FROM publicidad.representante_socio_comercial WHERE id = ?", rep))
                .isEqualTo("REVOCADO");
        assertThat(accesos.revocados).doesNotContain(ventas);
        accesos.caida = false;
        assertThat(cambios.revocar(socio, rep, clave, portal(admin), false)
                        .vinculo()
                        .estado())
                .isEqualTo("REVOCADO");
        assertThat(accesos.revocados).containsExactly(ventas);
    }

    static UUID vinculo(UUID socio, UUID usuario) {
        return fixtura.fetchOne(
                        "SELECT id FROM publicidad.representante_socio_comercial WHERE socio_comercial_id = ? AND usuario_id = ?",
                        socio,
                        usuario)
                .get(0, UUID.class);
    }

    @Test
    @DisplayName(
            "rechaza · D9 fila 25: el operador que lista los usuarios del socio deja 1 fila de rastro por persona; el administrador del socio no; sin origen el operador no lee")
    void listarDejaRastroSoloDelOperador() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        UUID atencion = vinculado(socio, "ATENCION");
        UUID operador = usuario();

        // correcto: el operador lista (operador = true) y deja una fila por persona vinculada
        int n = cu145.listar(socio, sesionDe(operador), true, "10.0.0.8").size();
        assertThat(n).isGreaterThanOrEqualTo(2);
        assertThat(contar("SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", operador))
                .isEqualTo(n);
        assertThat(contar(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id IN (?, ?)",
                        operador,
                        admin,
                        atencion))
                .isEqualTo(2);

        // limite: el administrador del socio lista lo suyo y no escribe rastro de lectura ajena
        cu145.listar(socio, portal(admin), false, "10.0.0.8");
        assertThat(contar("SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", admin))
                .isZero();

        // invalido: el operador sin origen de la peticion no lee
        UUID sinOrigen = usuario();
        assertThatThrownBy(() -> cu145.listar(socio, sesionDe(sinOrigen), true, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(contar("SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?", sinOrigen))
                .isZero();
    }
}
