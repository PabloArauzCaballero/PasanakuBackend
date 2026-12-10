package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CodigosDeDesafioEnBase;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;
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
 * F1.L4.M16 + F1.L4.M17 · el estado de seguridad del step-up vive en la base, no en la memoria de una replica: con DOS
 * instancias de identidad contra la MISMA base (PostgreSQL real), el desafio que abre una lo verifica la otra y el titular
 * recibe el codigo por el canal; un solo uso, acierte o no; vencido no sirve; y en un retiro la evidencia sale ligada al
 * retiro. El canal de correo es un doble declarado ({@link CorreoEnMemoria}); la base, el emisor y los dos adaptadores son
 * los reales.
 */
class CU04DesafiosEntreReplicasTest {

    private static final String PEPPER = "pepper-de-prueba-de-al-menos-32-caracteres";
    private static final String DESTINO = "ana@example.com";
    private static final String PACTO = "contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json";

    private static DSLContext dsl;
    private static TransactionTemplate transaccion;
    private static FixturaDeIdentidad fixtura;
    private static AccesoRepositorio accesos;
    private static CorreoDeAccesoRepositorio correos;

    @BeforeAll
    static void armar() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        fixtura = new FixturaDeIdentidad(dsl);
        PoliticaDeSegundoFactor.sembrar(dsl);
        accesos = mock(AccesoRepositorio.class);
        when(accesos.factorActivo(any(), any())).thenReturn(Optional.of("CORREO"));
        when(accesos.factorReinscritoDesde(any(), any(), any())).thenReturn(false);
        // El correo verificado de la persona: lo que el alta confirma. Doble declarado; el envio real es del canal.
        correos = mock(CorreoDeAccesoRepositorio.class);
        when(correos.correoVerificadoDe(any(), any())).thenReturn(Optional.of(DESTINO));
    }

    /** Una replica de identidad: su propio {@code DesafioLocal} y su propio {@code CU04StepUp}, sobre la misma base. */
    private record Replica(DesafioLocal factor, CU04StepUp stepUp, CorreoEnMemoria correo) {}

    private static Replica replica(Reloj reloj) {
        var correo = new CorreoEnMemoria();
        var factor = new DesafioLocal(correo, new CodigosDeDesafioEnBase(dsl, new SecretoDeInvitacion(PEPPER)), reloj);
        var stepUp = new CU04StepUp(
                new Datos(dsl),
                accesos,
                factor,
                new EmisorDeAcceso("", ""),
                new Outbox("identidad"),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24),
                new DesafiosDeStepUpRepositorio(),
                reloj,
                correos);
        return new Replica(factor, stepUp, correo);
    }

    /**
     * {@code CU04StepUp.verificar} declara {@code noRollbackFor = ErrorDeNegocio}: un codigo malo se rechaza PERO el consumo
     * del desafio se confirma. {@code TransactionTemplate} no aplica reglas de rollback, asi que se emula: el rechazo se
     * atrapa dentro de la transaccion (que confirma) y se vuelve a lanzar despues.
     */
    private static CU04StepUp.Evidencia verificarComoEnProduccion(
            CU04StepUp stepUp, UUID desafioId, String codigo, ContextoSesion ctx) {
        var rechazo = new AtomicReference<ErrorDeNegocio>();
        var evidencia = transaccion.execute(t -> {
            try {
                return stepUp.verificar(desafioId, codigo, ctx);
            } catch (ErrorDeNegocio rechazado) {
                rechazo.set(rechazado);
                return null;
            }
        });
        if (rechazo.get() != null) {
            throw rechazo.get();
        }
        return evidencia;
    }

    private static ContextoSesion como(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static UUID persona() {
        return fixtura.usuario("+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999));
    }

    @Test
    @DisplayName(
            "Dado un step-up emitido por una replica · Cuando el codigo se verifica en otra · Entonces se acepta, y el titular recibio el codigo por el canal")
    void abreUnaVerificaOtra() {
        UUID usuario = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());

        // A abre el desafio: abrir resuelve el factor y entrega el codigo por el canal (igual que el login por correo).
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(usuario));
        });
        assertThat(a.correo().enviados).hasSize(1);
        assertThat(a.correo().ultimo().destino()).isEqualTo(DESTINO);
        String codigo = a.correo().ultimo().codigo();

        // B no sabe nada de A: todo el estado esta en la base.
        var evidencia = verificarComoEnProduccion(b.stepUp(), desafio.id(), codigo, como(usuario));

        assertThat(evidencia.jwt()).isNotBlank();
        System.out.println("M16 | desafio " + desafio.id() + " abierto en A y verificado en B: evidencia emitida, jti "
                + evidencia.jti());
    }

    @Test
    @DisplayName(
            "rechaza: un desafio ya presentado no se reutiliza, con un codigo malo o con el bueno (un solo uso, acierte o no)")
    void unSoloUsoAcierteONo() {
        UUID usuario = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(usuario));
        });
        String codigo = a.correo().ultimo().codigo();
        String malo = codigo.equals("000000") ? "000001" : "000000";

        // El primer intento es malo y consume el desafio (el rechazo no deshace el consumo: noRollbackFor).
        assertThatThrownBy(() -> verificarComoEnProduccion(b.stepUp(), desafio.id(), malo, como(usuario)))
                .isInstanceOf(ErrorDeNegocio.class);
        // Reintentar con el codigo CORRECTO sobre el mismo desafio, en cualquier replica, ya no sirve.
        assertThatThrownBy(() -> verificarComoEnProduccion(a.stepUp(), desafio.id(), codigo, como(usuario)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-08");
    }

    @Test
    @DisplayName(
            "rechaza: un codigo malo no deshace el consumo del desafio (verificar declara noRollbackFor ErrorDeNegocio)")
    void verificarNoDeshaceElConsumo() throws Exception {
        var tx = CU04StepUp.class
                .getMethod("verificar", UUID.class, String.class, ContextoSesion.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertThat(tx.noRollbackFor()).contains(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("rechaza: el desafio de otra persona no lo consume una intrusa ni se lo quema a su dueno")
    void soloLoConsumeSuDueno() {
        UUID duena = persona();
        UUID intrusa = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(duena));
        });
        String codigo = a.correo().ultimo().codigo();

        assertThatThrownBy(() -> verificarComoEnProduccion(b.stepUp(), desafio.id(), codigo, como(intrusa)))
                .isInstanceOf(ErrorDeNegocio.class);

        var evidencia = verificarComoEnProduccion(b.stepUp(), desafio.id(), codigo, como(duena));
        assertThat(evidencia.jwt()).isNotBlank();
    }

    @Test
    @DisplayName("rechaza: un desafio vencido (cinco minutos) no se verifica en otra replica")
    void vencidoNoSirve() {
        UUID usuario = persona();
        Instant inicio = Instant.now();
        var a = replica(Reloj.fijo(inicio));
        var b = replica(Reloj.fijo(inicio.plus(Duration.ofMinutes(6))));
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(usuario));
        });
        String codigo = a.correo().ultimo().codigo();

        assertThatThrownBy(() -> verificarComoEnProduccion(b.stepUp(), desafio.id(), codigo, como(usuario)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU04-08");
    }

    @Test
    @DisplayName(
            "concurrencia: dos presentaciones simultaneas del mismo desafio en dos replicas, gana una sola (el UPDATE condicional de la base decide)")
    void gananteUnico() throws Exception {
        UUID usuario = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", como(usuario));
        });
        String codigo = a.correo().ultimo().codigo();
        var salida = Executors.newFixedThreadPool(2);
        var largada = new CountDownLatch(1);
        try {
            Callable<Boolean> deA = presentar(a, desafio.id(), codigo, usuario, largada);
            Callable<Boolean> deB = presentar(b, desafio.id(), codigo, usuario, largada);
            var fa = salida.submit(deA);
            var fb = salida.submit(deB);
            largada.countDown();
            int aceptadas = (fa.get() ? 1 : 0) + (fb.get() ? 1 : 0);
            assertThat(aceptadas).isEqualTo(1);
        } finally {
            salida.shutdownNow();
        }
    }

    private static Callable<Boolean> presentar(
            Replica replica, UUID desafioId, String codigo, UUID usuario, CountDownLatch largada) {
        return () -> {
            largada.await();
            try {
                verificarComoEnProduccion(replica.stepUp(), desafioId, codigo, como(usuario));
                return true;
            } catch (ErrorDeNegocio rechazado) {
                return false;
            }
        };
    }

    @Test
    @DisplayName(
            "Dado un retiro de 10.00 BOB con step-up ligado · Cuando se verifica en otra replica · Entonces la evidencia lleva la huella de ESE retiro")
    void laEvidenciaSaleLigadaAlRetiro() throws Exception {
        UUID usuario = persona();
        var a = replica(Reloj.delSistema());
        var b = replica(Reloj.delSistema());
        var ligadura = LigaduraDeRetiro.de(
                        "RETIRO",
                        "11111111-1111-4111-8111-111111111111",
                        "22222222-2222-4222-8222-222222222222",
                        "10.00",
                        "BOB",
                        "clave-1")
                .orElseThrow();
        var desafio = transaccion.execute(t -> {
            return a.stepUp().abrir("RETIRO", Optional.empty(), Optional.of(ligadura), como(usuario));
        });

        var evidencia = transaccion.execute(
                t -> b.stepUp().verificar(desafio.id(), a.correo().ultimo().codigo(), como(usuario)));

        // El vector sale del pacto con nucleo-financiero: el mismo archivo que lee la prueba del consumidor.
        java.nio.file.Path raiz = java.nio.file.Path.of("").toAbsolutePath();
        while (raiz != null && !java.nio.file.Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        var vector = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(java.nio.file.Files.readString(raiz.resolve(PACTO)))
                .path("vector");
        assertThat(ligadura.huella()).isEqualTo(vector.path("huella").asText());
        assertThat(SignedJWT.parse(evidencia.jwt()).getJWTClaimsSet().getStringClaim("ligadura"))
                .isEqualTo(ligadura.huella());
    }

    @Test
    @DisplayName("rechaza: una ligadura a medias, con monto mal formado o con otro proposito (AP-CU04-12)")
    void ligaduraInvalida() {
        assertThatThrownBy(() -> LigaduraDeRetiro.de("RETIRO", UUID.randomUUID().toString(), null, "10.00", "BOB", "c"))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> LigaduraDeRetiro.de(
                        "RETIRO",
                        UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(),
                        "10.5",
                        "BOB",
                        "c"))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> LigaduraDeRetiro.de(
                        "ADMIN", UUID.randomUUID().toString(), UUID.randomUUID().toString(), "10.00", "BOB", "c"))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(LigaduraDeRetiro.de("RETIRO", null, null, null, null, null)).isEmpty();
    }
}
