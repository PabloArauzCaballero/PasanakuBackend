package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.kyc.aplicacion.BorradoresDelAlta;
import bo.aportaya.kyc.infraestructura.BorradorOnboardingRepositorio;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El borrador del alta en {@code kyc.borrador_onboarding}, contra PostgreSQL real.
 *
 * <p>H4.S3.M4 (AMB-F5): la mitad de kyc del {@code BorradorOnboardingRepositorioTest} de identidad. Los casos del
 * borrador vigente y del expirado vienen de sus {@code resolverResultado} (ahora los lee
 * {@code POST /kyc/borradores/consulta}); el de eliminar, igual. El armado del resultado y la cuenta incompleta se
 * quedaron en identidad. Se suman: el documento de la cuenta incompleta sin el numero y el borrado idempotente.
 */
class BorradorOnboardingRepositorioTest {

    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-10-21T12:00:00Z");

    private static DSLContext dsl;
    private static DSLContext dslFixtura;
    private static TransactionTemplate tx;
    private static BorradorOnboardingRepositorio repositorio;
    private static BorradoresDelAlta borradores;

    @BeforeAll
    static void preparar() {
        var ds = ComoElServicio.conRol("svc_kyc");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(ds), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        tx = new TransactionTemplate(TransaccionesDePrueba.gestor(ds));
        repositorio = new BorradorOnboardingRepositorio();
        borradores = new BorradoresDelAlta(
                repositorio, new RegistroRepositorio(), new Datos(dsl), Reloj.fijo(AHORA.toInstant()));
        ExpedientesDePrueba.usar(dslFixtura);
    }

    private static int borradoresDe(String correo) {
        return (Integer)
                dslFixtura.fetchValue("SELECT count(*)::int FROM kyc.borrador_onboarding WHERE correo = ?", correo);
    }

    @Test
    @DisplayName("consultar · sin borrador ni documento no devuelve nada")
    void sinBorradorNiDocumento() {
        var lo = tx.execute(s -> borradores.loDelAlta("inexistente@example.com", UUID.randomUUID(), "traza"));

        assertThat(lo.borrador()).isEmpty();
        assertThat(lo.documento()).isEmpty();
    }

    @Test
    @DisplayName("consultar · con borrador vigente devuelve los datos")
    void conBorradorDevuelveLosDatos() {
        String correoUnico = "borrador-" + UUID.randomUUID() + "@example.com";
        dslFixtura.execute(
                "INSERT INTO kyc.borrador_onboarding (correo, telefono_e164, nombres, apellidos, fecha_nacimiento, paso_pendiente, actualizado_en, expira_en) VALUES (?, ?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz)",
                correoUnico,
                "+59171111111",
                "Ana",
                "Quispe",
                LocalDate.of(1990, 1, 1),
                "datos",
                AHORA,
                AHORA.plusDays(7));

        var lo = tx.execute(s -> borradores.loDelAlta(correoUnico, null, "traza"));

        assertThat(lo.borrador()).isPresent();
        assertThat(lo.borrador().get().nombres()).isEqualTo("Ana");
        assertThat(lo.borrador().get().pasoPendiente()).isEqualTo("datos");
        assertThat(lo.documento()).isEmpty();
    }

    @Test
    @DisplayName("consultar · borrador expirado no se devuelve (expira_en en el pasado)")
    void borradorExpiradoNoSeDevuelve() {
        String correoUnico = "expirado-" + UUID.randomUUID() + "@example.com";
        dslFixtura.execute(
                "INSERT INTO kyc.borrador_onboarding (correo, telefono_e164, nombres, apellidos, fecha_nacimiento, paso_pendiente, actualizado_en, expira_en) VALUES (?, ?, 'Viejo', 'Borrador', DATE '1990-01-01', 'datos', ?::timestamptz, ?::timestamptz)",
                correoUnico,
                "+59179999999",
                AHORA.minusDays(10),
                AHORA.minusDays(1));

        var lo = tx.execute(s -> borradores.loDelAlta(correoUnico, null, "traza"));

        assertThat(lo.borrador()).isEmpty();
    }

    @Test
    @DisplayName("consultar · la cuenta incompleta con documento devuelve tipo, lugar y vencimiento, sin el numero")
    void documentoDeLaCuentaIncompleta() {
        UUID usuario = UUID.randomUUID();
        ExpedientesDePrueba.expediente(usuario, "EN_REVISION", true);
        dslFixtura.execute(
                "UPDATE kyc.documento_identidad SET fecha_expiracion = DATE '2031-01-31' WHERE usuario_id = ?",
                usuario);

        var lo = tx.execute(s -> borradores.loDelAlta("sin-borrador@example.com", usuario, "traza"));

        assertThat(lo.documento()).isPresent();
        assertThat(lo.documento().get().tipo()).isEqualTo("CI");
        assertThat(lo.documento().get().lugarExpedicion()).isEqualTo("LP");
        assertThat(lo.documento().get().fechaExpiracion()).isEqualTo(LocalDate.of(2031, 1, 31));
    }

    @Test
    @DisplayName("eliminar · borra el borrador de la base de datos, y repetirlo no es un error")
    void eliminarBorraBorrador() {
        String correoUnico = "eliminar-" + UUID.randomUUID() + "@example.com";
        dslFixtura.execute(
                "INSERT INTO kyc.borrador_onboarding (correo, telefono_e164, nombres, apellidos, fecha_nacimiento, paso_pendiente, actualizado_en, expira_en) VALUES (?, '+59179000000', 'A', 'B', DATE '2000-01-01', 'datos', now(), now() + interval '7 days')",
                correoUnico);

        tx.execute(s -> {
            borradores.eliminar(correoUnico, "traza");
            return null;
        });
        tx.execute(s -> {
            borradores.eliminar(correoUnico, "traza");
            return null;
        });

        assertThat(borradoresDe(correoUnico)).isZero();
    }
}
