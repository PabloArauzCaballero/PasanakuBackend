package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.kyc.aplicacion.AperturaDelExpediente;
import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionIniciada;
import bo.aportaya.kyc.aplicacion.CU02IniciarVerificacion;
import bo.aportaya.kyc.dominio.DocumentoDeIdentidad;
import bo.aportaya.kyc.infraestructura.RegistroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
 * CU-02 diferido (2026-10-17): la persona que abrio su cuenta sin documento lo envia despues, cuando quiere operar con
 * dinero.
 *
 * <p>H4.S3.M4: son los casos de {@code CU02IniciarVerificacion} de {@code CU01AltaSinDocumentoTest} (identidad), que
 * se mudaron con el caso de uso. kyc ya no toca la cuenta: donde la prueba de identidad miraba
 * {@code usuario.estado} (INCOMPLETO_KYC → PENDIENTE_VERIFICACION) ahora mira el aviso {@code kyc.verificacion_iniciada}
 * en el outbox de kyc —exactamente uno cuando abre, ninguno cuando rechaza—, que es lo que identidad consume para hacer
 * esa transicion. Las cuentas son UUID al azar: kyc no ve {@code identidad.usuario}.
 */
class CU02IniciarVerificacionTest {

    private static final Reloj RELOJ = Reloj.delSistema();
    private static final String PIMIENTA = "pimienta-de-prueba";
    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static CU02IniciarVerificacion iniciar;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        var registros = new RegistroRepositorio();
        iniciar = new CU02IniciarVerificacion(
                new Datos(dsl),
                registros,
                new AperturaDelExpediente(registros, new AvisoDeVerificacionIniciada(new Outbox("kyc"))),
                RELOJ);
        ExpedientesDePrueba.usar(dsl);
    }

    /** Numeros sinteticos que no chocan entre corridas sobre el mismo contenedor. */
    private static String numero() {
        return String.valueOf(10_000_000 + (Math.abs(UUID.randomUUID().hashCode()) % 80_000_000));
    }

    private static DocumentoDeIdentidad carnet(String numero, LocalDate vence) {
        return DocumentoDeIdentidad.de(DocumentoDeIdentidad.Tipo.CI, numero, PIMIENTA, "BO", "LP", vence);
    }

    static UUID enviar(UUID usuario, DocumentoDeIdentidad documento) {
        return transaccion.execute(e -> iniciar.ejecutar(
                usuario,
                documento,
                "cifrado:" + documento.hashNumero(),
                UUID.randomUUID().toString()));
    }

    private static long filas(String tabla, UUID usuario) {
        String consulta =
                switch (tabla) {
                    case "documento_identidad" -> "SELECT count(*) FROM kyc.documento_identidad WHERE usuario_id = ?";
                    case "verificacion_kyc" -> "SELECT count(*) FROM kyc.verificacion_kyc WHERE usuario_id = ?";
                    default -> throw new IllegalArgumentException(tabla);
                };
        return dsl.fetchOne(consulta, usuario).get(0, Long.class);
    }

    /** Cuantos avisos {@code kyc.verificacion_iniciada} dejo esta persona en el outbox. */
    private static long avisosDe(UUID usuario) {
        return dsl.fetchOne(
                        "SELECT count(*) FROM kyc.evento_dominio WHERE tipo = ? AND payload->>'usuarioId' = ?",
                        AvisoDeVerificacionIniciada.TIPO,
                        usuario.toString())
                .get(0, Long.class);
    }

    @Test
    @DisplayName(
            "Dada una cuenta sin documento · Cuando envia su carnet vigente · Entonces abre una verificacion EN_REVISION y avisa a identidad una vez")
    void enviaSuDocumentoDespues() {
        UUID usuario = UUID.randomUUID();

        UUID verificacion = enviar(usuario, carnet(numero(), RELOJ.hoy().plusYears(3)));

        assertThat(dsl.fetchOne(
                                "SELECT estado FROM kyc.verificacion_kyc WHERE id = ? AND usuario_id = ?",
                                verificacion,
                                usuario)
                        .get(0, String.class))
                .isEqualTo("EN_REVISION");
        assertThat(filas("documento_identidad", usuario)).isEqualTo(1);
        assertThat(avisosDe(usuario)).isEqualTo(1);
        assertThat(ExpedientesDePrueba.avisos(AvisoDeVerificacionIniciada.TIPO, verificacion))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una verificacion ya iniciada · Cuando se envia otra vez · Entonces AP-CU01-12 y sigue habiendo una sola")
    void noSeAbreDosVeces() {
        UUID usuario = UUID.randomUUID();
        enviar(usuario, carnet(numero(), RELOJ.hoy().plusYears(3)));

        assertThatThrownBy(() -> enviar(usuario, carnet(numero(), RELOJ.hoy().plusYears(3))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-12"));
        assertThat(filas("verificacion_kyc", usuario)).isEqualTo(1);
        assertThat(filas("documento_identidad", usuario)).isEqualTo(1);
        assertThat(avisosDe(usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un carnet que ya tiene otra cuenta · Cuando se envia · Entonces AP-CU01-03 campo documento y no se abre nada")
    void documentoDeOtraCuenta() {
        String repetido = numero();
        enviar(UUID.randomUUID(), carnet(repetido, RELOJ.hoy().plusYears(3)));
        UUID usuario = UUID.randomUUID();

        assertThatThrownBy(() -> enviar(usuario, carnet(repetido, RELOJ.hoy().plusYears(3))))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU01-03");
                    assertThat(e.detalle()).containsEntry("campo", "documento");
                });
        assertThat(filas("verificacion_kyc", usuario)).isZero();
        assertThat(avisosDe(usuario)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un carnet vencido o sin fecha · Cuando se envia · Entonces se rechaza (AP-CU01-07 / AP-CU01-10) sin escribir nada")
    void documentoVencidoOSinFecha() {
        UUID usuario = UUID.randomUUID();
        String numero = numero();

        assertThatThrownBy(() -> enviar(usuario, carnet(numero, RELOJ.hoy().minusDays(1))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-07"));
        assertThatThrownBy(() -> enviar(usuario, carnet(numero, null)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-10"));
        assertThat(filas("documento_identidad", usuario)).isZero();
        assertThat(avisosDe(usuario)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un carnet que vence hoy · Cuando se envia · Entonces abre la verificacion porque el ultimo dia todavia vale")
    void venceHoyTodaviaVale() {
        UUID usuario = UUID.randomUUID();

        enviar(usuario, carnet(numero(), RELOJ.hoy()));

        assertThat(filas("verificacion_kyc", usuario)).isEqualTo(1);
        assertThat(avisosDe(usuario)).isEqualTo(1);
    }

    /**
     * La precondicion va en la escritura (regla 96.3.2): dos envios de la MISMA persona a la vez no abren dos
     * verificaciones. El segundo espera el candado del titular y despues ve la primera (AP-CU01-12).
     */
    @Test
    @DisplayName("Dados dos envios simultaneos de la misma persona · Entonces se abre UNA verificacion y un solo aviso")
    void dosEnviosSimultaneosAbrenUna() throws Exception {
        UUID usuario = UUID.randomUUID();
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            Future<?> uno = hilos.submit(() -> intentar(usuario));
            Future<?> otro = hilos.submit(() -> intentar(usuario));
            uno.get();
            otro.get();
        } finally {
            hilos.shutdownNow();
        }

        assertThat(filas("verificacion_kyc", usuario)).isEqualTo(1);
        assertThat(filas("documento_identidad", usuario)).isEqualTo(1);
        assertThat(avisosDe(usuario)).isEqualTo(1);
    }

    private static void intentar(UUID usuario) {
        try {
            enviar(usuario, carnet(numero(), RELOJ.hoy().plusYears(1)));
        } catch (ErrorDeNegocio yaIniciada) {
            assertThat(yaIniciada.codigo().valor()).isEqualTo("AP-CU01-12");
        }
    }
}
