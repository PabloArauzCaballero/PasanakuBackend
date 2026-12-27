package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.CU69Enlace;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.infraestructura.InvitacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-69 · Quien ya integra el grupo y abre una invitacion a su numero lee AP-CU69-03 aunque el grupo este lleno o le
 * falte algun otro requisito, sin que se gaste el enlace ni se ocupe un cupo. Sobre PostgreSQL real; datos sinteticos.
 */
class CU69YaIntegraElGrupoTest extends BaseDeCU68 {

    private static final String YA_INTEGRA = "AP-CU69-03";

    private CU69Enlace enlace;
    private CanjearInvitacion canjes;
    private UUID grupo;
    private UUID token;
    private UUID invitacion;
    private UUID integrante;

    @BeforeEach
    void preparar() {
        var invitar = new CU69Invitar(
                new Datos(dsl), new InvitacionRepositorio(), new Outbox("grupos"), Reloj.delSistema(), Ids.seguros());
        enlace = new CU69Enlace(new Datos(dsl), new Outbox("grupos"));
        canjes = new CanjearInvitacion(new Datos(dsl), invitar, postularCU);
        criterioVigente();
        grupo = grupoConCupoLibre();
        integrante = dslFixtura
                .fetchOne(
                        "SELECT usuario_id FROM grupos.participante WHERE grupo_id=? AND estado='ACTIVO' LIMIT 1",
                        grupo)
                .get(0, UUID.class);
        dslFixtura.execute(
                """
                INSERT INTO grupos.reglamento_grupo
                  (grupo_id, version, contenido, hash_contenido, clausulas_mora, clausulas_abandono, vigente_desde,
                   redactado_por)
                SELECT ?, 1, 'Reglamento de prueba.', ?, 'Recargo.', 'Retiro.', now(), ?
                 WHERE NOT EXISTS (SELECT 1 FROM grupos.reglamento_grupo WHERE grupo_id=?)
                """,
                grupo,
                "e".repeat(64),
                integrante,
                grupo);
        token = fixtura.tokenDeInvitacion();
        invitacion = new InvitacionRepositorio()
                .crear(
                        dslFixtura,
                        grupo,
                        "+59176000000",
                        "Contacto",
                        integrante,
                        token,
                        "ENLACE",
                        OffsetDateTime.now().minusMinutes(1),
                        OffsetDateTime.now().plusDays(1));
    }

    @Test
    @DisplayName("Dado quien ya integra el grupo con una invitación vigente a su número · "
            + "Cuando la canjea · "
            + "Entonces recibe 422 AP-CU69-03 a esa persona, y el enlace no se consume")
    void elGrupoLlenoNoTapaQueYaLoIntegra() {
        llenarElGrupo();

        assertThat(rechazo(() -> canjear(integrante, true))).isEqualTo(YA_INTEGRA);
        // Tampoco lo tapa la verificacion de identidad que le falte.
        assertThat(rechazo(() -> canjear(integrante, false))).isEqualTo(YA_INTEGRA);
        assertThat(rechazo(() -> abrir(integrante))).isEqualTo(YA_INTEGRA);
        nadaCambio();
        // A quien no lo integra se le dice lo suyo: el grupo no tiene lugar.
        assertThat(rechazo(() -> canjear(fixtura.usuario(), true))).isEqualTo("AP-CU68-04");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACEPTADO_PENDIENTE_FIRMA", "EN_MORA", "SUSPENDIDO"})
    void otrosEstadosTambienIntegran(String estado) {
        ponerEstado(estado);

        assertThat(rechazo(() -> canjear(integrante, true))).isEqualTo(YA_INTEGRA);
        assertThat(rechazo(() -> abrir(integrante))).isEqualTo(YA_INTEGRA);
        nadaCambio();
    }

    @Test
    void quienNoLoIntegraSigueSuCamino() {
        dslFixtura.execute(
                "UPDATE grupos.participante SET fecha_salida=now() WHERE grupo_id=? AND usuario_id=?",
                grupo,
                integrante);
        ponerEstado("RETIRADO");

        for (UUID persona : new UUID[] {integrante, fixtura.usuario()}) {
            assertThatCode(() -> canjear(persona, true)).doesNotThrowAnyException();
            assertThatCode(() -> abrir(persona)).doesNotThrowAnyException();
        }
    }

    @Test
    void elEnlaceQueNoSirveNoDiceNada() {
        dslFixtura.execute(
                "UPDATE grupos.invitacion SET fecha_expiracion=now()-interval '1 second' WHERE id=?", invitacion);

        assertThatCode(() -> abrir(integrante)).doesNotThrowAnyException();
        assertThat(rechazo(() -> canjear(integrante, true))).isEqualTo("AP-CU69-05");
    }

    @Test
    void dosALaVezNoOcupanOtroCupo() throws Exception {
        String hash = transaccion.execute(
                t -> enlace.datosDe(token, contexto(integrante)).hashReglamento());
        var salida = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var primero = hilos.submit(() -> aceptarCuando(salida, hash));
            var segundo = hilos.submit(() -> aceptarCuando(salida, hash));
            salida.countDown();
            assertThat(primero.get(10, TimeUnit.SECONDS)).isEqualTo(YA_INTEGRA);
            assertThat(segundo.get(10, TimeUnit.SECONDS)).isEqualTo(YA_INTEGRA);
        }
        nadaCambio();
        assertThat(contar("SELECT count(*)::int FROM grupos.cupo WHERE grupo_id=? AND estado='LIBRE'", grupo))
                .isEqualTo(1);
    }

    private String aceptarCuando(CountDownLatch salida, String hash) throws InterruptedException {
        salida.await();
        return rechazo(() -> transaccion.execute(t ->
                enlace.aceptar(token, UUID.randomUUID(), hash, "127.0.0.1", BigDecimal.ZERO, contexto(integrante))));
    }

    private void canjear(UUID persona, boolean kyc) {
        var entrada = new CU68Postular.EntradaPostulacion(
                grupo, (short) 1, "Hola", false, BigDecimal.ZERO, kyc, 50, 0, uno(), uno(), uno(), uno());
        transaccion.executeWithoutResult(t -> canjes.comprobarAntesDeConsumir(invitacion, entrada, contexto(persona)));
    }

    private void abrir(UUID persona) {
        transaccion.executeWithoutResult(t -> enlace.exigirQueNoIntegre(token, contexto(persona)));
    }

    private static ContextoSesion contexto(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private void llenarElGrupo() {
        dslFixtura.execute("UPDATE grupos.cupo SET estado='RESERVADO' WHERE grupo_id=? AND estado='LIBRE'", grupo);
    }

    private void ponerEstado(String estado) {
        dslFixtura.execute(
                "UPDATE grupos.participante SET estado=? WHERE grupo_id=? AND usuario_id=?", estado, grupo, integrante);
    }

    /** El enlace sigue sin usar, no nacio ninguna solicitud y la persona esta una sola vez. */
    private void nadaCambio() {
        assertThat(contar("SELECT count(*)::int FROM grupos.invitacion WHERE id=? AND estado='ENVIADA'", invitacion))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM grupos.solicitud_ingreso WHERE grupo_id=?", grupo))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM grupos.participante WHERE grupo_id=? AND usuario_id=?",
                        grupo,
                        integrante))
                .isEqualTo(1);
    }

    private static String rechazo(Runnable intento) {
        try {
            intento.run();
        } catch (ErrorDeNegocio rechazo) {
            return rechazo.codigo().valor();
        }
        return "sin rechazo";
    }
}
