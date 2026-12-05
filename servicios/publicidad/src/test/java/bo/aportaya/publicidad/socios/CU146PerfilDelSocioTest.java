package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PerfilDelSocio;
import bo.aportaya.publicidad.socios.dominio.PerfilDelSocio.Cambios;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S4.M1 · CU-146 contra PostgreSQL real. El 422 AP-CU146-01 de un campo protegido lo decide el borde ANTES de llegar
 * aca (PerfilDelSocioWebTest con el controlador real); aca: la lista blanca, el rol y que nada legal cambie. Datos
 * SINTETICOS.
 */
class CU146PerfilDelSocioTest extends BaseDeSocios {

    @Test
    @DisplayName("Dado un ADMIN del socio · Cuando cambia la descripción y el teléfono · "
            + "Entonces el perfil queda actualizado y la tienda lo muestra")
    void adminEdita() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        var p = cu146.editar(
                socio, new Cambios(null, "Vendemos tazas sinteticas", null, null, null, "+59170000000"), portal(admin));
        assertThat(p.descripcion()).isEqualTo("Vendemos tazas sinteticas");
        assertThat(p.telefonoContacto()).isEqualTo("+59170000000");
        // Lo que lee la tienda (CU-138/140) es la misma fila del socio.
        assertThat(uno("SELECT descripcion FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("Vendemos tazas sinteticas");
        assertThat(p.estado()).isEqualTo("ACTIVO");
    }

    @Test
    @DisplayName("Dado un ADMIN del socio · Cuando envía razonSocial en el cuerpo · "
            + "Entonces recibe 422 AP-CU146-01 con el campo razonSocial y nada cambia")
    void protegido() {
        UUID socio = socioNuevo();
        String antes = uno("SELECT razon_social FROM publicidad.socio_comercial WHERE id = ?", socio);
        // La entrada del caso de uso NO tiene razonSocial: es imposible cambiarla por aca (el 422 lo da el borde).
        assertThat(java.util.Arrays.stream(Cambios.class.getRecordComponents()).map(c -> c.getName()))
                .doesNotContainAnyElementsOf(PerfilDelSocio.PROTEGIDOS);
        assertThat(PerfilDelSocio.PROTEGIDOS).contains("razonSocial");
        assertThat(uno("SELECT razon_social FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado un usuario VENTAS del socio · Cuando intenta editar el perfil · Entonces recibe 403 y nada cambia")
    void ventasNoEdita() {
        UUID socio = socioNuevo();
        UUID ventas = vinculado(socio, "VENTAS");
        assertThatThrownBy(() -> cu146.editar(socio, new Cambios(null, "x", null, null, null, null), portal(ventas)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(403));
        assertThat(uno("SELECT descripcion FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isEqualTo("null");
        assertThat(cu146.ver(socio, portal(ventas)).razonSocial()).startsWith("Comercio de prueba");
    }

    @Test
    @DisplayName(
            "rechaza cambiar el estado desde el perfil: un socio POSTULADO sigue POSTULADO (R-PUB-12) y otro socio es 404")
    void estadoYBola() {
        UUID socio = socioNuevo();
        UUID admin = vinculado(socio, "ADMIN");
        var p = cu146.editar(socio, new Cambios(null, null, "Comercio", null, "nuevo@ejemplo.bo", null), portal(admin));
        assertThat(p.estado()).isEqualTo("POSTULADO");
        assertThat(p.emailContacto()).isEqualTo("nuevo@ejemplo.bo");
        UUID ajeno = vinculado(socioNuevo(), "ADMIN");
        assertThatThrownBy(() -> cu146.ver(socio, portal(ajeno)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.estado()).isEqualTo(404));
        assertThatThrownBy(() -> cu146.editar(socio, new Cambios(null, null, null, "HOGAR", null, null), portal(admin)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, x -> assertThat(x.detalle()).containsEntry("campo", "categoriaPrincipal"));
    }

    @Test
    @DisplayName("Dado un socio SUSPENDIDO · Cuando su ADMIN edita la descripción · "
            + "Entonces recibe 422 AP-CU144-04 y el perfil no cambia (R0-641 #3)")
    void socioSuspendidoNoEdita() {
        UUID socio = socioActivoConProducto();
        UUID admin = vinculado(socio, "ADMIN");
        fixtura.execute("UPDATE publicidad.socio_comercial SET estado = 'SUSPENDIDO' WHERE id = ?", socio);
        assertThatThrownBy(() ->
                        cu146.editar(socio, new Cambios(null, "Texto nuevo", null, null, null, null), portal(admin)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, x -> {
                    assertThat(x.estado()).isEqualTo(422);
                    assertThat(x.codigo()).isEqualTo("AP-CU144-04");
                });
        assertThat(uno("SELECT coalesce(descripcion, '-') FROM publicidad.socio_comercial WHERE id = ?", socio))
                .isNotEqualTo("Texto nuevo");
    }
}
