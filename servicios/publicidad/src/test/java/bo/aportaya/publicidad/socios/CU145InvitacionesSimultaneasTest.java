package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.aplicacion.AsignacionDeAcceso;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-145 · dos personas invitando a la misma a la vez, y lo que nucleo-financiero sabe de cada una. */
class CU145InvitacionesSimultaneasTest extends BaseDePermisos {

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
}
