package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc;
import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc.Resultado;
import bo.aportaya.identidad.aplicacion.ActivacionPorVerificacionKyc.VerificacionResuelta;
import bo.aportaya.identidad.aplicacion.ConsultarNivelKyc;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Contrato de nivel de KYC: correcto (propio), límite (inexistente) e inválido (ajeno).
 *
 * <p>H4.S3.M4 (REV-F FAIL-1): el expediente se mudó a {@code kyc}, pero {@link ConsultarNivelKyc} sigue en identidad y
 * lee {@code identidad.usuario.nivel_kyc}, que ahora es la PROYECCIÓN que fija {@link ActivacionPorVerificacionKyc} al
 * consumir {@code kyc.verificacion_resuelta} (AMB-F7). Las tres pruebas de dev se conservan con su nombre y sus
 * aserciones; la del propio nivel suma que lo leído es lo que dejó el consumidor. Datos sintéticos (FixturaDeIdentidad).
 */
class CU02NivelKycTest {
    private static DSLContext dsl;
    private static DSLContext siembra;
    private static TransactionTemplate tx;
    private static FixturaDeIdentidad fixtura;
    private static ConsultarNivelKyc consulta;
    private static ActivacionPorVerificacionKyc activacion;

    @BeforeAll
    static void preparar() {
        DataSource ds = ComoElServicio.conRol("svc_identidad");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(ds), SQLDialect.POSTGRES);
        siembra = TransaccionesDePrueba.siembra(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        fixtura = new FixturaDeIdentidad(siembra);
        consulta = new ConsultarNivelKyc(new Datos(dsl));
        activacion = new ActivacionPorVerificacionKyc(new Datos(dsl));
    }

    private static String telefono() {
        return TelefonosDePrueba.unico();
    }

    private ContextoSesion ctx(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    @Test
    void cadaPersonaLeeSuPropioNivel() {
        UUID usuario = fixtura.usuario(telefono());
        assertThat(tx.<String>execute(s -> consulta.ejecutar(usuario, ctx(usuario, "PARTICIPANTE"))))
                .isEqualTo("BASICO");

        // La fuente del nivel es la proyeccion de kyc.verificacion_resuelta: lo que fija el consumidor es lo que se
        // lee.
        UUID pendiente = fixtura.usuario(telefono());
        siembra.execute(
                "UPDATE identidad.usuario SET estado = 'PENDIENTE_VERIFICACION', nivel_kyc = 'NINGUNO' WHERE id = ?",
                pendiente);
        var resuelta = new VerificacionResuelta(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                pendiente,
                "APROBADA",
                "INTERMEDIO",
                fixtura.usuario(telefono()));
        assertThat(tx.<Resultado>execute(s -> activacion.aplicar(resuelta))).isEqualTo(Resultado.ACTIVADA);
        assertThat(tx.<String>execute(s -> consulta.ejecutar(pendiente, ctx(pendiente, "PARTICIPANTE"))))
                .isEqualTo("INTERMEDIO");
    }

    @Test
    void unParticipanteNoLeeElNivelDeOtraPersona() {
        UUID usuario = fixtura.usuario(telefono());
        UUID otro = fixtura.usuario(telefono());
        assertThatThrownBy(() -> tx.execute(s -> consulta.ejecutar(usuario, ctx(otro, "PARTICIPANTE"))))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> tx.execute(s -> consulta.ejecutar(usuario, ctx(otro, "ORGANIZADOR"))))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void personaInexistenteNoDevuelveUnNivelInventado() {
        UUID fantasma = UUID.randomUUID();
        assertThatThrownBy(() -> tx.execute(s -> consulta.ejecutar(fantasma, ctx(fantasma, "PARTICIPANTE"))))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
