package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.ConfirmarVerificacionCorreo;
import bo.aportaya.identidad.aplicacion.ConsumoDelCodigoDeCorreo;
import bo.aportaya.identidad.dominio.BorradorOnboardingDatos;
import bo.aportaya.identidad.dominio.ResultadoConfirmacionCorreo;
import bo.aportaya.identidad.dominio.puertos.ExpedienteEnKyc;
import bo.aportaya.identidad.infraestructura.BorradorOnboardingRepositorio;
import bo.aportaya.identidad.infraestructura.BorradorOnboardingRepositorio.UsuarioIncompleto;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El resultado de la confirmacion de correo para un alta a medias (AMB-F5, opcion a): la parte de identidad.
 *
 * <p>H4.S3.M4: el borrador vive en {@code kyc} (sus casos —guardar, vigente, expirado, eliminar— se mudaron con la tabla
 * a {@code servicios/kyc}). Aca queda lo que identidad hace: leer la cuenta incompleta de SU base (PostgreSQL real) y
 * combinarla con lo que kyc devuelve, que se simula con el DOBLE declarado {@link KycEnMemoria} en sus tres niveles
 * (correcto: borrador de kyc; limite: solo el documento de la cuenta incompleta; invalido: kyc caido).
 */
class BorradorOnboardingRepositorioTest {

    private static DSLContext dsl;
    private static DSLContext siembra;
    private static TransactionTemplate tx;
    private static final BorradorOnboardingRepositorio repositorio = new BorradorOnboardingRepositorio();

    @BeforeAll
    static void preparar() {
        DataSource ds = ComoElServicio.conRol("svc_identidad");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(ds), SQLDialect.POSTGRES);
        siembra = TransaccionesDePrueba.siembra(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
    }

    /** Una cuenta INCOMPLETO_KYC sintetica (datos inventados para la prueba). */
    private static String cuentaIncompleta() {
        UUID id = UUID.randomUUID();
        String correo = "incompleto-" + id + "@example.com";
        tx.execute(s -> TransaccionesDePrueba.comoDueno(siembra)
                .execute(
                        "INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, correo, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES (?, ?, 'Incompleto', 'KYC', ?, ?, DATE '1995-01-01', 'INCOMPLETO_KYC', 'BASICO', 'es', 'America/La_Paz', now())",
                        id,
                        "AY-" + id.toString().substring(0, 8),
                        TelefonosDePrueba.unico(),
                        correo));
        return correo;
    }

    /** La sesion con la que el alta confirma un correo: todavia no hay cuenta de nadie. */
    private static bo.aportaya.plataforma.dominio.ContextoSesion sistema() {
        return bo.aportaya.plataforma.dominio.ContextoSesion.deSistema(
                UUID.randomUUID(),
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
    }

    /** La confirmacion con el codigo ya consumido: la transaccion del codigo se dobla, lo que se prueba es lo de despues. */
    private static ResultadoConfirmacionCorreo confirmar(String correo, ExpedienteEnKyc kyc) {
        Optional<UsuarioIncompleto> incompleto = tx.execute(s -> new bo.aportaya.plataforma.datos.Datos(dsl)
                .conContexto(sistema(), d -> repositorio.usuarioIncompleto(d, correo)));
        var consumo = mock(ConsumoDelCodigoDeCorreo.class);
        when(consumo.ejecutar(any(), any(), any(), any(), any(), any()))
                .thenReturn(new bo.aportaya.identidad.infraestructura.VerificacionCorreoRepositorio.Confirmacion(
                        incompleto, false));
        return new ConfirmarVerificacionCorreo(consumo, kyc)
                .ejecutar(UUID.randomUUID(), correo, "123456", "ip", "ua", null);
    }

    private static BorradorOnboardingDatos borradorDe(String correo) {
        return new BorradorOnboardingDatos(
                correo,
                "+59171111111",
                "Ana",
                "Quispe",
                LocalDate.of(1990, 1, 1),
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

    @Test
    @DisplayName("resolverResultado · sin borrador ni usuario incompleto devuelve verificada=true, incompleto=false")
    void sinBorradorNiUsuarioIncompletoDevuelveResultadoLimpio() {
        ResultadoConfirmacionCorreo resultado =
                confirmar("inexistente-" + UUID.randomUUID() + "@example.com", new KycEnMemoria());

        assertThat(resultado.verificada()).isTrue();
        assertThat(resultado.onboardingIncompleto()).isFalse();
        assertThat(resultado.borrador()).isNull();
    }

    @Test
    @DisplayName("correcto · con borrador vigente en kyc devuelve onboardingIncompleto=true y los datos del borrador")
    void conBorradorDevuelveOnboardingIncompleto() {
        String correo = "borrador-" + UUID.randomUUID() + "@example.com";
        var kyc = new KycEnMemoria();
        kyc.conBorrador(correo, new ExpedienteEnKyc.BorradorDelAlta(Optional.of(borradorDe(correo)), Optional.empty()));

        ResultadoConfirmacionCorreo resultado = confirmar(correo, kyc);

        assertThat(resultado.verificada()).isTrue();
        assertThat(resultado.onboardingIncompleto()).isTrue();
        assertThat(resultado.borrador()).isNotNull();
        assertThat(resultado.borrador().nombres()).isEqualTo("Ana");
        assertThat(resultado.borrador().pasoPendiente()).isEqualTo("datos");
    }

    @Test
    @DisplayName("resolverResultado · usuario con estado INCOMPLETO_KYC devuelve onboardingIncompleto=true")
    void usuarioIncompletoDevuelveOnboardingIncompleto() {
        String correo = cuentaIncompleta();

        ResultadoConfirmacionCorreo resultado = confirmar(correo, new KycEnMemoria());

        assertThat(resultado.verificada()).isTrue();
        assertThat(resultado.onboardingIncompleto()).isTrue();
        assertThat(resultado.borrador().nombres()).isEqualTo("Incompleto");
        // Sin documento en kyc, lo que falta es el documento.
        assertThat(resultado.borrador().pasoPendiente()).isEqualTo("documento");
    }

    @Test
    @DisplayName(
            "limite · cuenta incompleta con documento en kyc: tipo, lugar y vencimiento, sin numero, y sigue la actividad")
    void usuarioIncompletoConDocumentoEnKyc() {
        String correo = cuentaIncompleta();
        var kyc = new KycEnMemoria();
        kyc.conBorrador(
                correo,
                KycEnMemoria.soloDocumento(
                        new ExpedienteEnKyc.DocumentoResumido("CI", "LP", LocalDate.of(2031, 3, 1))));

        ResultadoConfirmacionCorreo resultado = confirmar(correo, kyc);

        assertThat(resultado.borrador().tipoDocumento()).isEqualTo("CI");
        assertThat(resultado.borrador().lugarExpedicion()).isEqualTo("LP");
        assertThat(resultado.borrador().fechaExpiracion()).isEqualTo(LocalDate.of(2031, 3, 1));
        assertThat(resultado.borrador().numeroDocumento()).isNull();
        assertThat(resultado.borrador().pasoPendiente()).isEqualTo("actividad");
    }

    @Test
    @DisplayName(
            "invalido · kyc caido: el codigo queda confirmado y la cuenta incompleta vuelve sin documento (degradacion declarada)")
    void kycCaidoDegradaSinCaerse() {
        String correo = cuentaIncompleta();
        var kyc = new KycEnMemoria();
        kyc.caerse();

        ResultadoConfirmacionCorreo resultado = confirmar(correo, kyc);

        assertThat(resultado.verificada()).isTrue();
        assertThat(resultado.onboardingIncompleto()).isTrue();
        assertThat(resultado.borrador().pasoPendiente()).isEqualTo("documento");
    }
}
