package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CU08AsignarRol.EntradaAsignacion;
import bo.aportaya.identidad.aplicacion.CU08AsignarRol.SalidaAsignacion;
import bo.aportaya.identidad.aplicacion.ComprobarPermisoVigente;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-98 · lo que notificaciones pregunta antes de mandar un aviso de umbral. Base real y rol del servicio. */
class CU98PermisoVigenteTest extends BaseDeCU08 {

    @Test
    @DisplayName("correcto: con el permiso o el cargo vigente es que si; revocado el rol, es que no")
    void vigenteYRevocado() {
        UUID administrador = fixtura.usuario("+59172100098");
        UUID operador = fixtura.usuario("+59172100099");
        fixtura.factor(operador, "TOTP", true, true);
        UUID rol = fixtura.rolGlobal("CU98ROL");
        fixtura.darPermisoAlRol(rol, fixtura.permiso("CU98_VER", "cu98", "LEER", false));
        SalidaAsignacion asignada = transaccion.execute(e -> asignar.ejecutar(
                new EntradaAsignacion(
                        operador, rol, "GLOBAL", Optional.empty(), Optional.empty(), "justificacion de prueba"),
                comoAdministrador(administrador)));

        assertThat(tiene(operador, "OTRO", "CU98_VER")).isTrue();
        assertThat(tiene(operador, "CU98ROL")).isTrue();
        assertThat(tiene(operador, "OTRO")).isFalse();

        fixtura.sesionAbierta(operador);
        transaccion.execute(e -> revocar.ejecutar(asignada.asignacionId(), "prueba", comoAdministrador(administrador)));

        assertThat(tiene(operador, "CU98_VER", "CU98ROL")).isFalse();
    }

    @Test
    @DisplayName("rechaza a una cuenta que no existe")
    void cuentaQueNoExiste() {
        assertThat(tiene(UUID.randomUUID(), "CU98_VER")).isFalse();
    }

    private boolean tiene(UUID persona, String... pedidos) {
        var caso = new ComprobarPermisoVigente(new Datos(dsl), accesos, new UsuarioRepositorio(), Reloj.delSistema());
        return transaccion.execute(e -> caso.alguno(persona, List.of(pedidos), comoAdministrador(UUID.randomUUID())));
    }
}
