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

/** Lo comun de las pruebas de CU-145: invitar con un acceso y esperar un rechazo. */
abstract class BaseDePermisos extends BaseDeSocios {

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

    static AsignacionDeAcceso en(String rol, UUID sucursal) {
        return new AsignacionDeAcceso(rol, List.of(), false, Set.of(sucursal));
    }
}
