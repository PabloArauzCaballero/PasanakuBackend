package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.ResolverNombresDeUsuariosInternos;
import bo.aportaya.identidad.infraestructura.NombresDeUsuariosInternosRepositorio;
import bo.aportaya.identidad.web.generado.modelo.EntradaAltaUsuarioInterno;
import bo.aportaya.plataforma.datos.Datos;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El alta y las lecturas del personal interno (CU-08) por su caso de uso, con el rol real del servicio (ADR-093): quien opera
 * ve lo que necesita y una sesion de participante no ve a nadie, aunque algo la dejara llegar hasta aca.
 */
class CU08PersonalConRolRealTest extends BaseDeGobiernoCU08 {

    private static UUID darDeAlta(UUID actor, String codigoDeRol) {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        var entrada = new EntradaAltaUsuarioInterno(
                "Prueba",
                "Sintetica",
                "personal." + sufijo + "@ejemplo.test",
                TelefonosDePrueba.unico(),
                LocalDate.of(1985, 6, 15),
                "Finanzas",
                "Analista de pruebas",
                codigoDeRol);
        entrada.setMotivo("Ingreso al equipo");
        entrada.setEvidenciaMfa(EVIDENCIA);
        return gestion.crear(entrada, como(actor)).getUsuarioId();
    }

    @Test
    @DisplayName(
            "Dado un operador dado de alta por su caso de uso · Cuando el personal lo consulta · Entonces lo ve con su rol · Y una"
                    + " sesion de participante no lo encuentra")
    void altaYConsulta() {
        enTransaccionQueSeDeshace(() -> {
            UUID actor = operador();
            String codigo =
                    "GU_B_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            rolLlamado(codigo);

            UUID nuevo = darDeAlta(actor, codigo);

            assertThat(gestion.consultar(nuevo, como(actor)))
                    .hasValueSatisfying(d -> assertThat(d.getRoles()).containsExactly(codigo));
            assertThat(gestion.consultar(nuevo, comoParticipante())).isEmpty();
        });
    }

    @Test
    @DisplayName(
            "Dado un operador activo · Cuando se resuelve su nombre · Entonces el personal lo lee · Y un participante no")
    void nombres() {
        enTransaccionQueSeDeshace(() -> {
            UUID actor = operador();
            UUID nuevo = darDeAlta(actor, codigoDe(rol()));
            var resolver =
                    new ResolverNombresDeUsuariosInternos(new Datos(dsl), new NombresDeUsuariosInternosRepositorio());

            assertThat(resolver.ejecutar(List.of(nuevo), como(actor))).hasSize(1);
            assertThat(resolver.ejecutar(List.of(nuevo), comoParticipante())).isEmpty();
        });
    }

    @Test
    @DisplayName(
            "Dado un rol con un permiso · Cuando el personal lista roles y permisos · Entonces los dos catalogos lo traen")
    void catalogos() {
        enTransaccionQueSeDeshace(() -> {
            String permiso =
                    "PRUEBA_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            String codigo = codigoDe(rol(permiso));
            var quien = como(operador());

            assertThat(gestion.listarRoles(quien))
                    .extracting(r -> r.getCodigo())
                    .contains(codigo);
            assertThat(gestion.listarPermisos(quien))
                    .extracting(p -> p.getCodigo())
                    .contains(permiso);
        });
    }

    private static String codigoDe(UUID rol) {
        return String.valueOf(semilla.fetchValue("SELECT codigo FROM identidad.rol WHERE id = ?", rol));
    }
}
