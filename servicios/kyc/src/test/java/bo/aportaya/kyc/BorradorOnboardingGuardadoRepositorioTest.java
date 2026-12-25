package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.aplicacion.GuardarBorradorOnboarding;
import bo.aportaya.kyc.dominio.BorradorOnboardingDatos;
import bo.aportaya.kyc.infraestructura.BorradorOnboardingRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * La ruta sin sesion {@code PUT /usuarios/verificaciones/correo/{id}/borrador} contra la base
 * real: solo escribe quien ya confirmo el codigo de ESE correo. Es el control compensatorio que
 * declara {@code PoliticaDeAcceso} para {@code guardarBorradorOnboarding}.
 *
 * <p>H4.S3.M4 (AMB-F5, opcion a): el token de correo es de identidad. Lo que antes se sembraba en
 * {@code identidad.token_verificacion} ahora lo contesta el doble {@link TitularesEnMemoria} con el contrato de
 * {@code POST /usuarios/verificaciones/correo/{id}/comprobacion}: confirmado para ese correo pasa; sin confirmar, de
 * otro correo o inexistente es AP-CU01-09. Los cuatro casos de identidad se conservan con su nombre y su asercion sobre
 * {@code kyc.borrador_onboarding}; la regla «solo CONSUMIDO» se prueba ahora del lado de identidad. Se suman el correo
 * en blanco (no se le pregunta a identidad) e identidad caida (AP-CU01-13, nada escrito).
 */
class BorradorOnboardingGuardadoRepositorioTest {

    private static final Instant AHORA = Instant.parse("2026-10-21T12:00:00Z");

    private static DSLContext dsl;
    private static TransactionTemplate tx;
    private TitularesEnMemoria identidad;
    private GuardarBorradorOnboarding caso;

    @BeforeAll
    static void preparar() {
        var pg = BaseDePrueba.contenedor();
        var ds = new DriverManagerDataSource(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(ds), SQLDialect.POSTGRES);
        tx = new TransactionTemplate(TransaccionesDePrueba.gestor(ds));
    }

    @BeforeEach
    void armar() {
        identidad = new TitularesEnMemoria();
        caso = new GuardarBorradorOnboarding(
                identidad,
                new BorradoresDelAlta(
                        new BorradorOnboardingRepositorio(),
                        new RegistroRepositorio(),
                        new Datos(dsl),
                        Reloj.fijo(AHORA)));
    }

    private static BorradorOnboardingDatos borrador(String correo) {
        return new BorradorOnboardingDatos(
                correo,
                "+59171234567",
                "Ana",
                "Quispe",
                LocalDate.of(1995, 6, 15),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "datos");
    }

    /** El caso de uso abre su transaccion por el proxy; aca, sin Spring, la abre la prueba. */
    private void guardar(UUID id, BorradorOnboardingDatos datos) {
        tx.execute(s -> caso.ejecutar(id, datos, UUID.randomUUID().toString()));
    }

    private static int borradoresDe(String correo) {
        return (Integer) dsl.fetchValue("SELECT count(*)::int FROM kyc.borrador_onboarding WHERE correo = ?", correo);
    }

    @Test
    @DisplayName("guardar · con el codigo ya confirmado (CONSUMIDO) y su correo, el borrador queda guardado")
    void conCodigoConfirmadoGuarda() {
        String correo = "confirmado-" + UUID.randomUUID() + "@example.com";
        UUID id = identidad.confirmado(correo);

        guardar(id, borrador(correo));

        assertThat(borradoresDe(correo)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · el codigo enviado pero NO confirmado (ENVIADO) no alcanza para guardar")
    void sinConfirmarElCodigoRechaza() {
        String correo = "enviado-" + UUID.randomUUID() + "@example.com";
        // Un codigo ENVIADO es, para el contrato, una verificacion que identidad no da por confirmada.
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> guardar(id, borrador(correo))).isInstanceOf(ErrorDeNegocio.class);
        assertThat(borradoresDe(correo)).isZero();
    }

    @Test
    @DisplayName("rechaza · un id de verificacion confirmado no escribe el borrador de OTRO correo")
    void otroCorreoRechaza() {
        String propio = "propio-" + UUID.randomUUID() + "@example.com";
        String ajeno = "ajeno-" + UUID.randomUUID() + "@example.com";
        UUID id = identidad.confirmado(propio);

        assertThatThrownBy(() -> guardar(id, borrador(ajeno))).isInstanceOf(ErrorDeNegocio.class);
        assertThat(borradoresDe(ajeno)).isZero();
    }

    @Test
    @DisplayName("rechaza · un id de verificacion inexistente no escribe nada")
    void idInexistenteRechaza() {
        String correo = "inexistente-" + UUID.randomUUID() + "@example.com";

        assertThatThrownBy(() -> guardar(UUID.randomUUID(), borrador(correo))).isInstanceOf(ErrorDeNegocio.class);
        assertThat(borradoresDe(correo)).isZero();
    }

    @Test
    @DisplayName("rechaza · sin correo es AP-CU01-07 y no se le pregunta a identidad")
    void correoEnBlancoRechaza() {
        identidad.caer(); // si se le preguntara, el codigo seria AP-CU01-13 y no AP-CU01-07

        assertThatThrownBy(() -> guardar(UUID.randomUUID(), borrador(" ")))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-07"));
    }

    @Test
    @DisplayName("invalido · con identidad caida es AP-CU01-13 y no se escribe nada")
    void identidadCaidaNoEscribe() {
        String correo = "caida-" + UUID.randomUUID() + "@example.com";
        UUID id = identidad.confirmado(correo);
        identidad.caer();

        assertThatThrownBy(() -> guardar(id, borrador(correo)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-13"));
        assertThat(borradoresDe(correo)).isZero();
    }
}
