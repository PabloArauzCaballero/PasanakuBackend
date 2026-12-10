package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ExportarUsuariosInternos;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.RolesYPermisosRepositorio;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L6.M09 · la exportacion del personal interno la arma el servidor, con el ROL REAL del servicio
 * ({@code svc_identidad}) y PostgreSQL real: una fila de rastro de lectura por persona exportada, en la misma
 * transaccion, y un archivo sin correo ni telefono. Datos sinteticos.
 */
class CU08ExportacionDelPersonalTest extends BaseDeGobiernoCU08 {

    private static ExportarUsuariosInternos exportador() {
        var accesos = new AccesosRepositorio();
        return new ExportarUsuariosInternos(
                new Datos(dsl),
                new UsuariosInternosRepositorio(
                        accesos, new Argon2Hasheador("pimienta-de-prueba"), new RolesYPermisosRepositorio(accesos)),
                Reloj.delSistema());
    }

    private static <T> T comoServicio(java.util.function.Supplier<T> trabajo) {
        return transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return trabajo.get();
        });
    }

    private static String codigoDeRol() {
        return "GU_M09_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    @Test
    @DisplayName(
            "correcto: exporta 3 personas con encabezado, sin correo ni telefono, y deja 3 filas de rastro de quien exporto")
    void exportaYDejaRastro() {
        String codigo = codigoDeRol();
        UUID rol = fixtura.rolGlobal(codigo);
        for (int i = 0; i < 3; i++) {
            fixtura.asignarRol(operador(), rol);
        }
        var administrador = como(operador());

        String csv = comoServicio(() -> exportador().exportar(null, codigo, null, administrador, "10.0.0.8"));

        String[] lineas = csv.split("\n");
        assertThat(lineas[0]).isEqualTo("codigoPublico,nombres,apellidos,departamento,cargo,estado,roles");
        assertThat(lineas).hasSize(4);
        assertThat(csv).doesNotContain("@");
        long filas = ((Number) dsl.fetchValue(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND justificacion LIKE 'CU-08: exportacion%'",
                        administrador.usuarioId()))
                .longValue();
        assertThat(filas).as("una fila por persona exportada").isEqualTo(3);
    }

    @Test
    @DisplayName("limite: un filtro sin coincidencias exporta solo el encabezado y no deja rastro")
    void sinCoincidencias() {
        var administrador = como(operador());

        String csv = comoServicio(
                () -> exportador().exportar(null, "NO_EXISTE_" + codigoDeRol(), null, administrador, "10.0.0.8"));

        assertThat(csv).isEqualTo("codigoPublico,nombres,apellidos,departamento,cargo,estado,roles\n");
        assertThat(((Number) dsl.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                                administrador.usuarioId()))
                        .longValue())
                .isZero();
    }

    @Test
    @DisplayName("limite: una celda que empieza como formula se neutraliza y una con coma se entrecomilla")
    void celdasPeligrosas() {
        assertThat(ExportarUsuariosInternos.celda("=SUMA(A1)")).isEqualTo("'=SUMA(A1)");
        assertThat(ExportarUsuariosInternos.celda("Perez, Juan")).isEqualTo("\"Perez, Juan\"");
        assertThat(ExportarUsuariosInternos.celda(null)).isEmpty();
    }

    @Test
    @DisplayName("invalido: sin origen de la peticion la exportacion falla cerrada y no deja rastro")
    void sinOrigen() {
        String codigo = codigoDeRol();
        fixtura.asignarRol(operador(), fixtura.rolGlobal(codigo));
        var administrador = como(operador());

        assertThatThrownBy(() -> comoServicio(() -> exportador().exportar(null, codigo, null, administrador, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(((Number) dsl.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                                administrador.usuarioId()))
                        .longValue())
                .isZero();
    }
}
