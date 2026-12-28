package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.AbrirTareaDeReclamo;
import bo.aportaya.cumplimiento.aplicacion.AbrirTareaDeReclamo.DevolucionRechazada;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.infraestructura.ReclamoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.TareaDeReclamoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-52 · la tarea que deja una devolucion rechazada (R-CON-09), con {@code svc_cumplimiento}. Datos SINTETICOS. */
class CU52TareaDeReclamoTest extends BaseDeCumplimiento {

    /** Un viernes a las 15:00 de La Paz: el plazo tiene que saltar el fin de semana. */
    private static final OffsetDateTime VIERNES = OffsetDateTime.parse("2026-08-14T19:00:00Z");

    private UUID usuario;
    private UUID reclamo;
    private AbrirTareaDeReclamo abrir;

    @BeforeEach
    void escenario() {
        usuario = fixtura.usuario();
        String punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        reclamo = transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(usuario, punto, "COMISION", "BILLETERA", null, "Me cobraron de mas.", "APP"),
                        como(usuario, "PARTICIPANTE")))
                .reclamoId();
        abrir = new AbrirTareaDeReclamo(
                new Datos(dsl),
                new ReclamoRepositorio(),
                new TareaDeReclamoRepositorio(),
                fecha -> fecha.getDayOfWeek() == DayOfWeek.SATURDAY || fecha.getDayOfWeek() == DayOfWeek.SUNDAY,
                2);
    }

    /** Otras pruebas borran reclamos: una tarea que quede apuntando a uno se lo impide. */
    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM cumplimiento.tarea_de_reclamo");
    }

    private static ContextoSesion como(UUID quien, String rol) {
        return ContextoSesion.de(quien, rol, new Traza(UUID.randomUUID().toString()));
    }

    private static DevolucionRechazada aviso(UUID evento, UUID devolucion, UUID reclamo) {
        return new DevolucionRechazada(
                evento,
                UUID.randomUUID(),
                devolucion,
                reclamo,
                "RECLAMO_PROCEDENTE",
                false,
                UUID.randomUUID(),
                VIERNES);
    }

    private boolean llega(DevolucionRechazada e) {
        return transaccion.execute(t -> abrir.abrir(e));
    }

    private int tareas(UUID devolucion) {
        return contar("SELECT count(*)::int FROM cumplimiento.tarea_de_reclamo WHERE origen_id = ?", devolucion);
    }

    private int ve(UUID quien, String rol) {
        return transaccion.execute(t -> new Datos(dsl).conContexto(como(quien, rol), d -> d.fetchOne(
                        "SELECT count(*)::int FROM cumplimiento.tarea_de_reclamo WHERE reclamo_id = ?", reclamo)
                .get(0, Integer.class)));
    }

    @Test
    @DisplayName(
            "reintento · el mismo aviso, u otro de la misma devolucion, deja una sola tarea; el plazo cuenta desde el"
                    + " rechazo y en dias habiles")
    void unaSola() {
        UUID evento = UUID.randomUUID();
        UUID devolucion = UUID.randomUUID();

        assertThat(llega(aviso(evento, devolucion, reclamo))).isTrue();
        assertThat(llega(aviso(evento, devolucion, reclamo))).isFalse();
        assertThat(llega(aviso(UUID.randomUUID(), devolucion, reclamo))).isFalse();

        assertThat(tareas(devolucion)).isEqualTo(1);
        var vence = dslFixtura
                .fetchOne("SELECT vence_en FROM cumplimiento.tarea_de_reclamo WHERE origen_id = ?", devolucion)
                .get(0, OffsetDateTime.class);
        assertThat(vence).isAfter(VIERNES.plusDays(3)).isBefore(VIERNES.plusDays(5));
    }

    @Test
    @DisplayName("concurrencia · dos avisos de la misma devolucion a la vez dejan una sola tarea")
    void aLaVez() throws Exception {
        UUID devolucion = UUID.randomUUID();
        Callable<Boolean> uno = () -> llega(aviso(UUID.randomUUID(), devolucion, reclamo));
        int nuevas = 0;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var f : hilos.invokeAll(List.of(uno, uno))) {
                nuevas += f.get() ? 1 : 0;
            }
        }
        assertThat(nuevas).isEqualTo(1);
        assertThat(tareas(devolucion)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · un reclamo que no existe no deja tarea ni marca el aviso: se puede volver a procesar")
    void reclamoInexistente() {
        UUID evento = UUID.randomUUID();
        UUID devolucion = UUID.randomUUID();
        assertThatThrownBy(() -> llega(aviso(evento, devolucion, UUID.randomUUID())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(tareas(devolucion)).isZero();
        assertThat(contar("SELECT count(*)::int FROM cumplimiento.evento_consumido WHERE id_evento = ?", evento))
                .isZero();
    }

    @Test
    @DisplayName("rls · la ve quien atiende; ni quien reclama aunque sea del cargo, ni un participante cualquiera")
    void quienLaVe() {
        llega(aviso(UUID.randomUUID(), UUID.randomUUID(), reclamo));
        UUID otra = fixtura.usuario();

        assertThat(ve(otra, "CUMPLIMIENTO")).isEqualTo(1);
        assertThat(ve(usuario, "CUMPLIMIENTO")).isZero();
        assertThat(ve(usuario, "PARTICIPANTE")).isZero();
        assertThat(ve(otra, "PARTICIPANTE")).isZero();
    }

    @Test
    @DisplayName("rechaza · la base no deja que la cierre quien rechazo, ni sin nota, ni que una resuelta cambie")
    void comoSeCierra() {
        UUID devolucion = UUID.randomUUID();
        llega(aviso(UUID.randomUUID(), devolucion, reclamo));
        String cierre =
                """
                UPDATE cumplimiento.tarea_de_reclamo
                   SET estado = 'RESUELTA', tomada_por = %1$s, tomada_en = now(), resuelta_por = %1$s, resuelta_en = now(),
                       decision = 'SE_PIDIO_OTRA', nota = %2$s
                 WHERE origen_id = ?""";
        String otra = "gen_random_uuid()";
        String nota = "'Se pidio otra devolucion por lo que quedaba.'";

        assertThatThrownBy(() -> dslFixtura.execute(cierre.formatted("rechazada_por", nota), devolucion))
                .hasStackTraceContaining("ck_tarea_de_reclamo_resuelta");
        assertThatThrownBy(() -> dslFixtura.execute(cierre.formatted(otra, "'corta'"), devolucion))
                .hasStackTraceContaining("ck_tarea_de_reclamo_resuelta");
        dslFixtura.execute(cierre.formatted(otra, nota), devolucion);
        assertThatThrownBy(() -> dslFixtura.execute(cierre.formatted(otra, nota), devolucion))
                .hasStackTraceContaining("R-CON-09");
    }

    @Test
    @DisplayName(
            "Dado un reembolso de cuota pedido desde un reclamo · Cuando llega dos veces el aviso de que se rechazó · Entonces queda una sola tarea de reembolso")
    void deUnReembolso() {
        UUID reembolso = UUID.randomUUID();
        var aviso = new DevolucionRechazada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                reembolso,
                reclamo,
                "DUPLICADO",
                false,
                UUID.randomUUID(),
                VIERNES,
                "REEMBOLSO");

        assertThat(llega(aviso)).isTrue();
        assertThat(llega(aviso)).isFalse();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.tarea_de_reclamo WHERE origen_clase = 'REEMBOLSO' AND origen_id = ?",
                        reembolso))
                .isEqualTo(1);

        var titular =
                new bo.aportaya.cumplimiento.aplicacion.TitularDelReclamo(new Datos(dsl), new ReclamoRepositorio());
        var servicio = como(UUID.randomUUID(), "SERVICIO_APORTES");
        assertThat(transaccion.<Boolean>execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_cumplimiento");
                    return titular.esDe(reclamo, usuario, servicio);
                }))
                .isTrue();
        assertThat(transaccion.<Boolean>execute(t -> titular.esDe(reclamo, UUID.randomUUID(), servicio)))
                .isFalse();
        assertThat(transaccion.<Boolean>execute(t -> titular.esDe(UUID.randomUUID(), usuario, servicio)))
                .isFalse();
    }
}
