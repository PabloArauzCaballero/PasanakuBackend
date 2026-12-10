package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.AnotarFotoEnExpediente;
import bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente.Cara;
import bo.aportaya.kyc.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ClaveObjeto;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F1.L4.M20 · IDCU-SEG-086, contra PostgreSQL real: una foto solo entra mientras el expediente no
 * tiene decision; despues de APROBADA, RECHAZADA o VENCIDA la evidencia anterior queda intacta.
 * Datos sinteticos (regla 97.6).
 */
class CUEvidenciaInmutableTest {

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static AnotarFotoEnExpediente anotar;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        anotar = new AnotarFotoEnExpediente(new ExpedienteRepositorio(), new Datos(dsl));
        ExpedientesDePrueba.usar(dsl);
    }

    private static ArchivoGuardado foto(UUID usuario, String cara) {
        return new ArchivoGuardado(
                ClaveObjeto.de(ExpedientesDePrueba.clave(usuario, cara)), "h".repeat(64), "image/jpeg", 10);
    }

    private void subir(UUID usuario, Cara cara) {
        transaccion.execute(e -> {
            anotar.ejecutar(
                    usuario,
                    cara,
                    foto(usuario, cara.name().toLowerCase()),
                    UUID.randomUUID().toString());
            return null;
        });
    }

    private String selfieDe(UUID usuario) {
        return (String) dsl.fetchValue("SELECT url_selfie FROM kyc.verificacion_kyc WHERE usuario_id = ?", usuario);
    }

    private String anversoDe(UUID usuario) {
        return (String) dsl.fetchValue("SELECT url_anverso FROM kyc.documento_identidad WHERE usuario_id = ?", usuario);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDIENTE", "EN_REVISION"})
    @DisplayName("Dado un expediente sin decisión · Cuando se sube una foto · Entonces se guarda")
    void sinDecisionAcepta(String estado) {
        UUID usuario = ExpedientesDePrueba.usuario();
        ExpedientesDePrueba.expediente(usuario, estado, true);

        subir(usuario, Cara.SELFIE);
        subir(usuario, Cara.ANVERSO);

        assertThat(selfieDe(usuario)).isNotNull();
        assertThat(anversoDe(usuario)).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"APROBADA", "RECHAZADA", "VENCIDA"})
    @DisplayName(
            "Dado un expediente ya decidido · Cuando se sube una foto (de la verificación o del documento) · Entonces se rechaza y la foto anterior queda intacta")
    void decididoRechaza(String estado) {
        UUID usuario = ExpedientesDePrueba.usuario();
        ExpedientesDePrueba.expediente(usuario, "PENDIENTE", true);
        subir(usuario, Cara.SELFIE);
        subir(usuario, Cara.ANVERSO);
        String selfieAntes = selfieDe(usuario);
        String anversoAntes = anversoDe(usuario);
        dsl.execute("UPDATE kyc.verificacion_kyc SET estado = ? WHERE usuario_id = ?", estado, usuario);

        for (Cara cara : new Cara[] {Cara.SELFIE, Cara.PERFIL_IZQUIERDO, Cara.ANVERSO, Cara.REVERSO}) {
            assertThatThrownBy(() -> subir(usuario, cara))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class, e -> assertThat(e.codigo()).isEqualTo(CodigoError.de(1, 8)));
        }

        assertThat(selfieDe(usuario)).isEqualTo(selfieAntes);
        assertThat(anversoDe(usuario)).isEqualTo(anversoAntes);
    }

    @Test
    @DisplayName(
            "Dado alguien sin expediente · Cuando se sube una foto · Entonces sigue el mensaje de siempre, no el de «ya resuelto»")
    void sinExpedienteConservaSuMensaje() {
        UUID usuario = ExpedientesDePrueba.usuario();

        assertThatThrownBy(() -> subir(usuario, Cara.SELFIE))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeDominio.class)
                .hasMessageContaining("Todavia no hay un expediente");
    }
}
