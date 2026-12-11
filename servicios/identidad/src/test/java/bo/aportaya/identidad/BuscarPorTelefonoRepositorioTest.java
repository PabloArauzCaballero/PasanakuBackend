package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.BuscarPorTelefono;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * D9 (H7.S5.M2 fila 2) contra PostgreSQL real y con el ROL REAL del servicio: la busqueda por telefono que hace el
 * organizador deja una fila de rastro sobre la persona encontrada, y nada si no existe (no se fabrica rastro de quien
 * no esta). Sin origen de la peticion no se lee. Datos SINTETICOS.
 */
class BuscarPorTelefonoRepositorioTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;
    private static BuscarPorTelefono busqueda;
    private static BuscarPorTelefono conTope3;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        fixtura = new FixturaDeIdentidad(dsl);
        busqueda = new BuscarPorTelefono(new Datos(dsl), new UsuarioRepositorio());
        conTope3 = new BuscarPorTelefono(
                new Datos(dsl), new UsuarioRepositorio(), bo.aportaya.plataforma.dominio.Reloj.delSistema(), 3);
    }

    private static ContextoSesion de(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static String telefono() {
        return "+5917" + String.format("%07d", Math.abs(UUID.randomUUID().hashCode() % 10_000_000));
    }

    /** Rastro sobre una PERSONA: la lectura de su fila. La fila de BUSQUEDA (afectado = el propio actor) cuenta intentos. */
    private static long rastro(UUID consultor) {
        return ((Number) dsl.fetchValue(
                        """
                        SELECT count(*) FROM comun.registro_acceso_datos
                        WHERE usuario_consultor_id = ? AND usuario_afectado_id <> usuario_consultor_id
                        """,
                        consultor))
                .longValue();
    }

    private static long busquedas(UUID actor) {
        return ((Number) dsl.fetchValue(
                        """
                        SELECT count(*) FROM comun.registro_acceso_datos
                        WHERE usuario_consultor_id = ? AND operacion = 'BUSQUEDA'
                        """,
                        actor))
                .longValue();
    }

    @Test
    @DisplayName("correcto: el organizador encuentra a la persona y queda 1 fila de rastro sobre ella")
    void encontradaDejaRastro() {
        String tel = telefono();
        UUID invitada = fixtura.usuario(tel);
        UUID organizador = fixtura.usuario(telefono());

        var encontrado = transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return busqueda.ejecutar(tel, de(organizador), "10.0.0.8");
        });

        assertThat(encontrado).contains(invitada);
        assertThat(((Number) dsl.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND tipo_dato = 'TELEFONO'",
                                organizador,
                                invitada))
                        .longValue())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: un telefono que no existe no deja rastro (no hay persona a quien atribuirlo)")
    void inexistenteNoDejaRastro() {
        UUID organizador = fixtura.usuario(telefono());

        var encontrado = transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return busqueda.ejecutar("+59170000001", de(organizador), "10.0.0.8");
        });

        assertThat(encontrado).isEmpty();
        assertThat(rastro(organizador)).isZero();
    }

    @Test
    @DisplayName("invalido: sin origen de la peticion la busqueda encontrada falla cerrado y no deja rastro")
    void sinOrigenNoSeLee() {
        String tel = telefono();
        fixtura.usuario(tel);
        UUID organizador = fixtura.usuario(telefono());

        assertThatThrownBy(() -> transaccion.execute(s -> {
                    dsl.execute("SET LOCAL ROLE svc_identidad");
                    return busqueda.ejecutar(tel, de(organizador), null);
                }))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(rastro(organizador)).isZero();
    }

    @Test
    @DisplayName(
            "F1.L4.M19 · tope persistente por actor: la busqueda numero 4 de la hora se rechaza sin consultar nada, y otro actor no se ve afectado")
    void topePorActor() {
        UUID actor = fixtura.usuario(telefono());
        UUID otro = fixtura.usuario(telefono());
        String existente = telefono();
        fixtura.usuario(existente);

        for (int i = 0; i < 3; i++) {
            transaccion.execute(s -> {
                dsl.execute("SET LOCAL ROLE svc_identidad");
                return conTope3.ejecutar("+59170000001", de(actor), "10.0.0.8"); // encuentre o no, cuenta
            });
        }
        assertThat(busquedas(actor)).isEqualTo(3);

        assertThatThrownBy(() -> transaccion.execute(s -> {
                    dsl.execute("SET LOCAL ROLE svc_identidad");
                    return conTope3.ejecutar(existente, de(actor), "10.0.0.8");
                }))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class)
                .extracting(e -> ((bo.aportaya.plataforma.dominio.ErrorDeNegocio) e)
                        .codigo()
                        .valor())
                .isEqualTo("AP-CU69-08");
        // El rechazo no consulto ni dejo rastro sobre la persona que si existia.
        assertThat(busquedas(actor)).isEqualTo(3);
        assertThat(rastro(actor)).isZero();

        var deOtro = transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_identidad");
            return conTope3.ejecutar(existente, de(otro), "10.0.0.9");
        });
        assertThat(deOtro).isPresent();
        assertThat(busquedas(otro)).isEqualTo(1);
    }
}
