package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.BitacoraDeCuenta;
import bo.aportaya.identidad.aplicacion.CU09CambiarCredencial;
import bo.aportaya.identidad.aplicacion.CambiarClaveDeCuenta;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** ADR-093 · una persona cambia SU clave con {@code svc_identidad}. Claves SINTETICAS. */
class CU09CambiarClaveRolRealTest extends BaseDeCuentaDeOperador {

    private static final String ACTUAL = "clave-sintetica-actual-1";
    private static final String NUEVA = "clave-sintetica-nueva-2";

    private CambiarClaveDeCuenta conRolReal;
    private TransactionTemplate enElServicio;

    @BeforeEach
    void armarConRolReal() {
        var fuente = ComoElServicio.conRol("svc_identidad");
        var datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        enElServicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        var outbox = new Outbox("identidad");
        conRolReal = new CambiarClaveDeCuenta(
                new CU09CambiarCredencial(
                        datos,
                        new UsuarioRepositorio(),
                        new CredencialRepositorio(),
                        hasheador,
                        new AccesoRepositorio(),
                        frenoDelCambio(datos, enElServicio.getTransactionManager()),
                        outbox,
                        Reloj.delSistema()),
                datos,
                new UsuarioRepositorio(),
                new BitacoraDeCuenta(Avisos.deIdentidad()),
                Reloj.delSistema(),
                10,
                5);
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(
                conRolReal, "conRastro", new bo.aportaya.identidad.aplicacion.RastroDeClaveOlvidada(outbox));
    }

    @Test
    @DisplayName("rls: la persona cambia su clave y se cierran sus otras sesiones; la de otra persona no cambia")
    void cambiaLaSuya() {
        UUID yo = persona("+59176200001");
        UUID otra = persona("+59176200002");
        UUID sesion = fixtura.sesionAbierta(yo);
        fixtura.sesionAbierta(yo);
        String hashAjeno = hash(otra);

        var salida = enElServicio.execute(t -> conRolReal.cambiar(ACTUAL, NUEVA, sesion, como(yo), DESDE));

        assertThat(salida.sesionesCerradas()).isPositive();
        assertThat(hasheador.coincide(NUEVA.toCharArray(), hash(yo))).isTrue();
        assertThat(hash(otra)).isEqualTo(hashAjeno);
        assertThat(dsl.fetch(
                                """
                                SELECT payload::text AS p FROM identidad.evento_dominio
                                 WHERE agregado_id = ? AND tipo = 'identidad.aviso_de_acceso_solicitado'
                                """,
                                yo)
                        .getValues("p", String.class))
                .as("se le avisa, una sola vez")
                .singleElement()
                .asString()
                .contains("CLAVE_CAMBIADA");
    }

    @Test
    @DisplayName("rechaza la clave actual equivocada y no toca nada")
    void rechazaLaEquivocada() {
        UUID yo = persona("+59176200003");
        UUID sesion = fixtura.sesionAbierta(yo);
        String antes = hash(yo);

        assertThatThrownBy(() -> enElServicio.execute(
                        t -> conRolReal.cambiar("otra-clave-cualquiera", NUEVA, sesion, como(yo), DESDE)))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(hash(yo)).isEqualTo(antes);
    }

    private static UUID persona(String telefono) {
        UUID usuario = fixtura.usuario(telefono);
        fixtura.credencial(usuario, hasheador.hashear(ACTUAL.toCharArray()));
        return usuario;
    }

    private static String hash(UUID usuario) {
        return dsl.fetchOne("SELECT hash_contrasena FROM identidad.credencial_acceso WHERE usuario_id = ?", usuario)
                .get(0, String.class);
    }

    private static ContextoSesion como(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }
}
