package bo.aportaya.notificaciones.chat;

import static bo.aportaya.notificaciones.chat.AvisosDeSoporteResilienciaTest.enlace;
import static bo.aportaya.notificaciones.chat.AvisosDeSoporteResilienciaTest.vencimiento;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.aplicacion.GestionarAvisosInternos;
import bo.aportaya.notificaciones.consumo.ConsumidorDeSoporteKafka;
import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.web.generado.modelo.AvisoInterno;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 306 · quien ve el aviso del ticket vencido que nadie tomo, desde el evento hasta la campana, contra PostgreSQL
 * real y con el rol del servicio ({@code svc_notificaciones}).
 */
class CU80TicketVencidoSinTomarTest extends BaseDePushDelChat {

    private ConsumidorDeSoporteKafka soporte;
    private GestionarAvisosInternos campana;
    private TransactionTemplate transaccionDelServicio;

    @BeforeEach
    void armarCampana() {
        DataSource fuente = ComoElServicio.conRol("svc_notificaciones");
        var gestor = new DataSourceTransactionManager(fuente);
        var datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        var internos = new AvisoInternoRepositorio();
        campana = new GestionarAvisosInternos(datos, internos, RELOJ);
        transaccionDelServicio = new TransactionTemplate(gestor);
        // El vencido no despacha nada por CU-80: solo escribe en la campana.
        soporte = new ConsumidorDeSoporteKafka(
                datos,
                mock(NotificacionRepositorio.class),
                mock(CU80DespacharNotificacion.class),
                internos,
                RELOJ,
                gestor);
    }

    @Test
    @DisplayName(
            "Dado un ticket vencido que nadie tomó · Cuando mira la campana quien tiene TICKET_ATENDER y después"
                    + " quien no lo tiene · Entonces el primero ve un solo aviso y el segundo no lo ve, no lo cuenta ni lo puede marcar")
    void soloLoVeQuienPuedeAtenderlo() {
        UUID ticket = UUID.randomUUID();
        soporte.alVencer(vencimiento(UUID.randomUUID(), ticket, ""));
        soporte.alVencer(vencimiento(UUID.randomUUID(), ticket, ""));
        UUID aviso = dslFixtura
                .fetchOne("SELECT id FROM notificaciones.aviso_interno WHERE enlace = ?", enlace(ticket))
                .get(0, UUID.class);
        ContextoSesion atiende = operador();
        ContextoSesion audita = operador();
        Set<String> conPermiso = Set.of("BACKOFFICE", "TICKET_ATENDER");
        // Un rol de soporte sin el permiso tampoco: decide el permiso, no el cargo.
        Set<String> sinPermiso = Set.of("BACKOFFICE", "SOPORTE", "AUDITORIA_LEER", "RECLAMO_ATENDER");

        assertThat(ve(audita, sinPermiso, ticket)).isZero();
        assertThat(sinLeer(audita, sinPermiso)).isZero();
        assertThat(marcar(aviso, audita, sinPermiso)).isEmpty();
        assertThat(marcarTodos(audita, sinPermiso)).isZero();

        assertThat(ve(atiende, conPermiso, ticket)).isEqualTo(1);
        assertThat(sinLeer(atiende, conPermiso)).isPositive();
        assertThat(marcar(aviso, atiende, conPermiso)).hasValue(atiende.usuarioId());
    }

    @Test
    @DisplayName(
            "Dado un aviso dirigido a un permiso que una persona ya marcó · Cuando lo mira otra con el mismo permiso"
                    + " · Entonces figura leído también para ella y conserva quién lo leyó primero")
    void leerloLoDaPorLeidoParaElEquipo() {
        UUID ticket = UUID.randomUUID();
        soporte.alVencer(vencimiento(UUID.randomUUID(), ticket, ""));
        Set<String> conPermiso = Set.of("TICKET_ATENDER");
        ContextoSesion primera = operador();
        ContextoSesion segunda = operador();

        assertThat(marcarTodos(primera, conPermiso)).isPositive();
        assertThat(sinLeer(segunda, conPermiso)).isZero();
        assertThat(ve(segunda, conPermiso, ticket))
                .as("leido sigue en la lista")
                .isEqualTo(1);
        UUID aviso = dslFixtura
                .fetchOne("SELECT id FROM notificaciones.aviso_interno WHERE enlace = ?", enlace(ticket))
                .get(0, UUID.class);
        assertThat(marcar(aviso, segunda, conPermiso)).hasValue(primera.usuarioId());
    }

    /** La sesion que identidad le abre al personal: es la que la politica de fila de {@code aviso_interno} deja pasar. */
    private static ContextoSesion operador() {
        return ContextoSesion.de(
                usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private long ve(ContextoSesion quien, Set<String> codigos, UUID ticket) {
        return transaccionDelServicio
                .execute(s -> campana.consultar(quien.usuarioId(), codigos, false, 100, quien))
                .getElementos()
                .stream()
                .filter(a -> enlace(ticket).equals(a.getEnlace()))
                .count();
    }

    private int sinLeer(ContextoSesion quien, Set<String> codigos) {
        return transaccionDelServicio
                .execute(s -> campana.consultar(quien.usuarioId(), codigos, true, 1, quien))
                .getTotalNoLeidos();
    }

    private Optional<UUID> marcar(UUID aviso, ContextoSesion quien, Set<String> codigos) {
        return transaccionDelServicio
                .execute(s -> campana.marcarLeido(aviso, codigos, quien))
                .map(AvisoInterno::getLeidoPor);
    }

    private int marcarTodos(ContextoSesion quien, Set<String> codigos) {
        return transaccionDelServicio
                .execute(s -> campana.marcarTodosLeidos(quien.usuarioId(), codigos, quien))
                .getModificados();
    }
}
