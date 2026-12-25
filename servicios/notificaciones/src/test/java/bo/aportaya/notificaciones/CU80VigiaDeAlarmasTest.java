package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.VigilarAlarmas;
import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.notificaciones.infraestructura.SenalDeVidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condición 173 · si el evaluador de alarmas se calla, otro proceso avisa. Contra PostgreSQL real y con el rol del
 * servicio, que es con el que corre: la campana tiene seguridad por fila. El reloj es propio.
 */
class CU80VigiaDeAlarmasTest extends BaseDeNotificaciones {

    private static final DataSource SERVICIO = ComoElServicio.conRol("svc_notificaciones");
    private final TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(SERVICIO));
    private final ContextoSesion evaluador = ContextoSesion.de(
            UUID.randomUUID(), "SERVICIO_ALARMAS", new Traza(UUID.randomUUID().toString()));
    private final ContextoSesion sistema = ContextoSesion.deSistema(
            UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));

    private Instant hora;
    private VigilarAlarmas vigia;

    @BeforeEach
    void preparar() {
        limpiar();
        hora = Instant.parse("2031-01-01T00:00:00Z");
        arrancar();
    }

    /** Un proceso nuevo, que no recuerda nada del anterior. */
    private void arrancar() {
        Reloj reloj = () -> hora;
        vigia = new VigilarAlarmas(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(SERVICIO), SQLDialect.POSTGRES)),
                new SenalDeVidaRepositorio(),
                new AvisoInternoRepositorio(),
                new Outbox("notificaciones"),
                reloj,
                Duration.ofMinutes(10));
    }

    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM notificaciones.senal_de_vida");
        dslFixtura.execute(
                "DELETE FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.alarmas_sin_revisar'");
        dslFixtura.execute("DELETE FROM notificaciones.aviso_interno WHERE titulo LIKE 'Las alarmas %'");
    }

    private void senal() {
        tx.executeWithoutResult(s -> vigia.recibirSenal(evaluador));
    }

    private void mirar() {
        tx.executeWithoutResult(s -> vigia.vigilar(sistema));
    }

    private void pasan(Duration cuanto) {
        hora = hora.plus(cuanto);
    }

    private List<String> avisos() {
        return dslFixtura
                .fetch(
                        """
                        SELECT rol_destinatario || ' · ' || titulo FROM notificaciones.aviso_interno
                         WHERE titulo LIKE 'Las alarmas %' ORDER BY creado_en, rol_destinatario
                        """)
                .getValues(0, String.class);
    }

    /** Lo que sale hacia identidad, que manda el correo. */
    private List<String> porCorreo() {
        return dslFixtura
                .fetch(
                        """
                        SELECT payload->>'codigo' || ' ' || (payload->>'situacion') FROM notificaciones.evento_dominio
                         WHERE tipo = 'notificaciones.alarmas_sin_revisar' AND payload->>'ultimaSenalEn' IS NOT NULL
                         ORDER BY ocurrido_en
                        """)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName("rechaza el silencio: a los 9:59 calla, a los 10 minutos avisa a los dos roles, una sola vez")
    void avisaALosDiezMinutos() {
        senal();
        pasan(Duration.ofMinutes(10).minusSeconds(1));
        mirar();
        assertThat(avisos()).isEmpty();

        pasan(Duration.ofSeconds(1));
        mirar();
        pasan(Duration.ofMinutes(30));
        mirar();
        assertThat(avisos())
                .containsExactly(
                        "ADMIN_PLATAFORMA · Las alarmas dejaron de revisarse",
                        "SYSTEMS_ADMIN · Las alarmas dejaron de revisarse");
    }

    @Test
    @DisplayName("rechaza que nadie se entere si nunca llega la primera señal")
    void nuncaLlegoUnaSenal() {
        mirar();
        assertThat(avisos()).isEmpty();
        pasan(Duration.ofMinutes(10));
        mirar();
        assertThat(avisos()).hasSize(2);
    }

    @Test
    @DisplayName("reintento: sigue callado, lo recuerda cada 4 horas y hasta 6 veces")
    void recuerdaConTope() {
        senal();
        pasan(Duration.ofMinutes(10));
        for (int horas = 0; horas < 72; horas++) {
            mirar();
            pasan(Duration.ofHours(1));
        }
        assertThat(avisos()).hasSize(2 * 7);
        assertThat(avisos()).filteredOn(a -> a.contains("siguen sin revisarse")).hasSize(2 * 6);
        assertThat(porCorreo()).as("entre medio solo la campana").containsExactly("ALR-44 DISPARADA", "ALR-44 SIGUE");
    }

    @Test
    @DisplayName("compensa: cuando vuelve lo dice, y si nadie supo que calló no dice nada")
    void avisaQueVolvio() {
        senal();
        pasan(Duration.ofMinutes(11));
        senal();
        assertThat(avisos()).as("volvió antes de que el vigía mirara").isEmpty();

        pasan(Duration.ofMinutes(11));
        mirar();
        senal();
        assertThat(avisos()).filteredOn(a -> a.contains("volvieron")).hasSize(2);
        pasan(Duration.ofMinutes(1));
        senal();
        mirar();
        assertThat(avisos()).hasSize(4);
        assertThat(porCorreo()).containsExactly("ALR-44 DISPARADA", "ALR-44 RESUELTA");
    }

    @Test
    @DisplayName(
            "compensa: si este servicio también estuvo caído, el primer aviso sale por correo aunque sea tarde, y avisa que volvió")
    void elPrimerAvisoSaleTarde() {
        senal();
        pasan(Duration.ofHours(5));
        arrancar();
        mirar();
        assertThat(avisos())
                .as("recién arrancado, el evaluador todavía no pudo dejar su señal")
                .isEmpty();
        pasan(Duration.ofMinutes(10));
        mirar();
        pasan(Duration.ofHours(4));
        mirar();
        assertThat(avisos())
                .filteredOn(a -> a.startsWith("SYSTEMS_ADMIN"))
                .containsExactly(
                        "SYSTEMS_ADMIN · Las alarmas dejaron de revisarse",
                        "SYSTEMS_ADMIN · Las alarmas siguen sin revisarse");
        assertThat(porCorreo()).containsExactly("ALR-44 DISPARADA");
        senal();
        assertThat(avisos()).filteredOn(a -> a.contains("volvieron")).hasSize(2);
        assertThat(porCorreo()).containsExactly("ALR-44 DISPARADA", "ALR-44 RESUELTA");
    }

    @Test
    @DisplayName("límite: si solo estuvo caído este servicio, al volver no acusa al evaluador")
    void soloEstuvoCaidoEsteServicio() {
        senal();
        pasan(Duration.ofMinutes(40));
        arrancar();
        mirar();
        pasan(Duration.ofMinutes(1));
        senal();
        mirar();
        assertThat(avisos()).isEmpty();
        assertThat(porCorreo()).isEmpty();
    }

    @Test
    @DisplayName("fuera de orden: una señal con hora más vieja no atrasa la guardada")
    void noRetrocede() {
        senal();
        Instant buena = hora;
        hora = hora.minusSeconds(120);
        senal();
        hora = buena.plus(Duration.ofMinutes(9));
        mirar();
        assertThat(avisos()).isEmpty();
    }

    @Test
    @DisplayName("concurrencia: ocho réplicas miran a la vez y sale un solo aviso por rol")
    void dosReplicasNoDuplican() throws Exception {
        senal();
        pasan(Duration.ofMinutes(10));
        var salida = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(8)) {
            var tareas = IntStream.range(0, 8)
                    .mapToObj(i -> hilos.submit(() -> {
                        salida.await();
                        mirar();
                        return null;
                    }))
                    .toList();
            salida.countDown();
            for (var t : tareas) {
                t.get();
            }
        }
        assertThat(avisos()).hasSize(2);
        assertThat(porCorreo()).containsExactly("ALR-44 DISPARADA");
    }
}
