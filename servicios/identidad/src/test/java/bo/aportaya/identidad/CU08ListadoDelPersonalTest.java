package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ListarUsuariosInternos;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.RolesYPermisosRepositorio;
import bo.aportaya.identidad.infraestructura.UsuariosInternosRepositorio;
import bo.aportaya.identidad.web.generado.modelo.UsuarioInternoResumen;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-08 · GU-17: el listado del personal interno se pagina con un cursor de dos mitades ({@code antesDe} +
 * {@code antesDeId}). Criterios de aceptacion de AP-CU08-12 (B-07). El rechazo se mide con el caso de uso armado SIN
 * base ({@code datos = null}): si consultara, fallaria con otra excepcion. La paginacion corre con el ROL REAL del
 * servicio ({@code svc_identidad}) y el contexto de un operador de BACKOFFICE. Datos sinteticos.
 */
class CU08ListadoDelPersonalTest extends BaseDeGobiernoCU08 {

    @Test
    @DisplayName("Dado un administrador de accesos que pide el listado del personal interno · Cuando manda antesDe sin"
            + " antesDeId, o antesDeId sin antesDe · Entonces se rechaza con AP-CU08-12 FILTRO_DE_LISTADO_INVALIDO · Y"
            + " no se consulta la base")
    void cursorAMedias() {
        var sinBase = new ListarUsuariosInternos(null, null, Reloj.delSistema());
        var administrador = como(UUID.randomUUID());

        assertThatThrownBy(() -> sinBase.listar(null, null, null, 10, OffsetDateTime.now(), null, administrador))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU08-12"));
        assertThatThrownBy(() -> sinBase.listar(null, null, null, 10, null, UUID.randomUUID(), administrador))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU08-12"));
    }

    @Test
    @DisplayName("Dado un administrador de accesos que pide la segunda página del personal interno · Cuando manda"
            + " antesDe y antesDeId de la última fila de la primera página · Entonces recibe las filas siguientes sin"
            + " repetir ninguna")
    void segundaPagina() {
        var accesos = new AccesosRepositorio();
        var listar = new ListarUsuariosInternos(
                new Datos(dsl),
                new UsuariosInternosRepositorio(
                        accesos, new Argon2Hasheador("pimienta-de-prueba"), new RolesYPermisosRepositorio(accesos)),
                Reloj.delSistema());
        String codigo = "GU_B07_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        UUID rol = fixtura.rolGlobal(codigo);
        for (int i = 0; i < 3; i++) {
            fixtura.asignarRol(operador(), rol);
        }
        var administrador = como(operador());

        List<UsuarioInternoResumen> primera =
                comoServicio(() -> listar.listar(null, codigo, null, 2, null, null, administrador));
        UsuarioInternoResumen ultima = primera.get(primera.size() - 1);
        List<UsuarioInternoResumen> segunda = comoServicio(
                () -> listar.listar(null, codigo, null, 2, ultima.getCreadoEn(), ultima.getId(), administrador));

        assertThat(primera).hasSize(2);
        assertThat(segunda).hasSize(1);
        List<UUID> recorridos = new ArrayList<>();
        primera.forEach(u -> recorridos.add(u.getId()));
        segunda.forEach(u -> recorridos.add(u.getId()));
        assertThat(recorridos).doesNotHaveDuplicates().hasSize(3);
    }

    private static <T> T comoServicio(java.util.function.Supplier<T> lectura) {
        return transaccion.execute(estado -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return lectura.get();
        });
    }
}
