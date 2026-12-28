package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.AtenderTareasDeReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaRespuesta;
import bo.aportaya.cumplimiento.aplicacion.EscalarTareasVencidas;
import bo.aportaya.cumplimiento.dominio.TareaAbierta;
import bo.aportaya.cumplimiento.dominio.TareaAbierta.Desde;
import bo.aportaya.cumplimiento.infraestructura.BandejaDeReclamosRepositorio;
import bo.aportaya.cumplimiento.infraestructura.GobiernoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.TareaDeReclamoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.TareaDeReclamoRepositorio.Nueva;
import bo.aportaya.cumplimiento.infraestructura.TareasAbiertasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-52 y R-CON-09 · tomar y resolver la tarea, con {@code svc_cumplimiento}. Datos SINTETICOS. */
class CU52AtenderTareasTest extends BaseDeCumplimiento {

    private static final String NOTA = "Se reviso el cobro y no correspondia devolver.";

    private final TareasAbiertasRepositorio repositorio = new TareasAbiertasRepositorio();
    private final AtenderTareasDeReclamo atender = new AtenderTareasDeReclamo(
            new Datos(dsl), repositorio, new BandejaDeReclamosRepositorio(), Reloj.delSistema(), Duration.ofDays(1));

    private String punto;
    private UUID reclama;
    private UUID rechazo;
    private UUID ana;
    private UUID beto;

    @BeforeEach
    void escenario() {
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        reclama = fixtura.usuario();
        rechazo = fixtura.usuario();
        ana = fixtura.usuario();
        beto = fixtura.usuario();
    }

    /** Otras pruebas borran reclamos: una tarea que quede apuntando a uno se lo impide. */
    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM cumplimiento.tarea_de_reclamo");
    }

    private static ContextoSesion como(UUID quien) {
        return ContextoSesion.de(
                quien, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private UUID reclamo() {
        return transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(reclama, punto, "COMISION", "BILLETERA", null, "Me cobraron de mas.", "APP"),
                        ContextoSesion.de(
                                reclama,
                                "PARTICIPANTE",
                                new Traza(UUID.randomUUID().toString()))))
                .reclamoId();
    }

    private UUID tarea(UUID reclamo, OffsetDateTime vence) {
        var devolucion = UUID.randomUUID();
        transaccion.executeWithoutResult(t -> new Datos(dsl).conContexto(sistema(), d -> new TareaDeReclamoRepositorio()
                .crear(
                        d,
                        new Nueva(
                                reclamo,
                                "COMISION",
                                devolucion,
                                "ERROR_DE_TARIFA",
                                false,
                                rechazo,
                                OffsetDateTime.now(),
                                vence))));
        return dslFixtura
                .fetchSingle("SELECT id FROM cumplimiento.tarea_de_reclamo WHERE origen_id = ?", devolucion)
                .get(0, UUID.class);
    }

    private UUID tarea() {
        return tarea(reclamo(), OffsetDateTime.now().plusDays(2));
    }

    private TareaAbierta tomar(UUID id, UUID quien) {
        return transaccion.execute(t -> atender.tomar(id, como(quien)));
    }

    private TareaAbierta resolver(UUID id, String nota, UUID quien) {
        return transaccion.execute(t -> atender.resolver(id, "NO_CORRESPONDE", nota, como(quien)));
    }

    private static void rechaza(org.assertj.core.api.ThrowableAssert.ThrowingCallable accion, String codigo) {
        assertThatThrownBy(accion).extracting("codigo").hasToString(codigo);
    }

    @Test
    @DisplayName(
            "reintento: la toma una persona y la resuelve; repetir la toma o la misma resolución responde lo mismo")
    void tomarYResolver() {
        var id = tarea();
        rechaza(() -> resolver(id, NOTA, ana), "AP-CU52-13");
        assertThat(tomar(id, ana).tomadaPor()).isEqualTo(ana);
        assertThat(tomar(id, ana)).isEqualTo(tomar(id, ana));
        rechaza(() -> tomar(id, beto), "AP-CU52-13");
        rechaza(() -> resolver(id, NOTA, beto), "AP-CU52-13");
        rechaza(() -> resolver(id, "   no va             ", ana), "AP-CU52-15");

        var resuelta = resolver(id, NOTA, ana);
        assertThat(resuelta.estado()).isEqualTo("RESUELTA");
        assertThat(resolver(id, NOTA, ana)).isEqualTo(resuelta);
        rechaza(() -> resolver(id, NOTA + " Otra.", ana), "AP-CU52-13");
        rechaza(() -> tomar(id, ana), "AP-CU52-13");
    }

    @Test
    @DisplayName("rechaza a quien rechazó la devolución, y a quien reclama ni le dice que la tarea existe")
    void quienNo() {
        var id = tarea();
        rechaza(() -> tomar(id, rechazo), "AP-CU52-14");
        rechaza(() -> tomar(id, reclama), "AP-CU52-12");
        rechaza(() -> resolver(id, NOTA, reclama), "AP-CU52-12");
        rechaza(() -> tomar(UUID.randomUUID(), ana), "AP-CU52-12");
        assertThat(tomar(id, ana).estado()).isEqualTo("TOMADA");
    }

    @Test
    @DisplayName("concurrencia: dos personas la toman a la vez y queda una sola")
    void aLaVez() throws Exception {
        var id = tarea();
        try (var hilos = Executors.newFixedThreadPool(2)) {
            List<Callable<Boolean>> intentos = new ArrayList<>();
            for (UUID quien : List.of(ana, beto)) {
                intentos.add(() -> {
                    try {
                        tomar(id, quien);
                        return true;
                    } catch (RuntimeException laTieneOtra) {
                        return false;
                    }
                });
            }
            int cuantas = 0;
            for (var f : hilos.invokeAll(intentos)) {
                cuantas += f.get() ? 1 : 0;
            }
            assertThat(cuantas).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("rechaza sacarle una tarea a quien la tiene en plazo; vencida, la puede tomar otra persona")
    void vencidaCambiaDeManos() {
        var id = tarea(reclamo(), OffsetDateTime.now().minusMinutes(1));
        tomar(id, ana);
        assertThat(tomar(id, beto).tomadaPor()).isEqualTo(beto);
        rechaza(() -> tomar(id, rechazo), "AP-CU52-14");
    }

    @Test
    @DisplayName(
            "Dada una tarea de un reclamo ya contestado y otra que vence antes · Cuando se listan · Entonces la urgente va primero")
    void orden() {
        var contestado = reclamo();
        var urgente = tarea(contestado, OffsetDateTime.now().minusYears(20).plusDays(1));
        var comun = tarea(reclamo(), OffsetDateTime.now().minusYears(20));
        respuestaCU.responder(new EntradaRespuesta(contestado, "DESFAVORABLE", "Corresponde.", null), como(ana));

        var primera = transaccion.execute(t -> atender.abiertas(null, null, 1, como(ana), "127.0.0.1"));
        assertThat(primera.hayMas()).isTrue();
        assertThat(primera.items()).singleElement().satisfies(t -> {
            assertThat(t.id()).isEqualTo(urgente);
            assertThat(t.urgente()).isTrue();
        });
        // Con el cursor de la urgente, la que sigue es la comun mas vieja y la urgente no se repite.
        var u = primera.items().getFirst();
        var ids = new ArrayList<UUID>();
        var desde = new Desde(u.urgente(), u.venceEn(), u.id());
        for (boolean sigue = true; sigue; ) {
            var cursor = desde;
            var pagina = transaccion.execute(t -> atender.abiertas(null, cursor, 100, como(ana), "127.0.0.1"));
            pagina.items().forEach(t -> ids.add(t.id()));
            sigue = pagina.hayMas();
            if (sigue) {
                var ultima = pagina.items().getLast();
                desde = new Desde(ultima.urgente(), ultima.venceEn(), ultima.id());
            }
        }
        assertThat(ids).contains(comun).doesNotContain(urgente).doesNotHaveDuplicates();

        // La del propio reclamo no se ve, ni preguntando por el.
        assertThat(transaccion
                        .execute(t -> atender.abiertas(contestado, null, 25, como(reclama), "127.0.0.1"))
                        .items())
                .isEmpty();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM comun.registro_acceso_datos
                         WHERE usuario_afectado_id = ? AND usuario_consultor_id = ? AND justificacion LIKE 'CU-52: tareas%'
                        """,
                        reclama, ana))
                .isPositive();
        resolverYa(urgente);
        resolverYa(comun);
    }

    private void resolverYa(UUID id) {
        tomar(id, ana);
        resolver(id, NOTA, ana);
    }

    @Test
    @DisplayName("evento duplicado: la tarea vencida deja un solo hallazgo aunque el control corra dos veces")
    void vencida() {
        var id = tarea(reclamo(), OffsetDateTime.now().minusMinutes(1));
        var enPlazo = tarea();
        var escalar = new EscalarTareasVencidas(
                new Datos(dsl), repositorio, new GobiernoRepositorio(), Reloj.delSistema(), Duration.ofDays(30), 200);
        var cuentas = transaccion.execute(t -> escalar.correr(sistema()));
        assertThat(cuentas.tareasVencidas()).isPositive();
        // Los dos reclamos vencen en cinco dias habiles: con treinta de anticipacion, ya cuentan.
        assertThat(cuentas.reclamosPorVencer()).isGreaterThanOrEqualTo(2);
        transaccion.execute(t -> escalar.correr(sistema()));
        String hallazgos = "SELECT count(*)::int FROM cumplimiento.hallazgo_auditoria WHERE codigo = ?";
        assertThat(contar(hallazgos, "TAR-" + id.toString().substring(0, 8))).isEqualTo(1);
        assertThat(contar(hallazgos, "TAR-" + enPlazo.toString().substring(0, 8)))
                .isZero();
        resolverYa(id);
    }

    @Test
    @DisplayName(
            "Dado un reclamo que espera su devolución · Cuando quien la autoriza pregunta la fecha límite · Entonces recibe solo la fecha")
    void limites() {
        var id = reclamo();
        var limites = transaccion.execute(t -> atender.limites(List.of(id, UUID.randomUUID()), como(ana)));
        assertThat(limites).singleElement().satisfies(l -> {
            assertThat(l.reclamoId()).isEqualTo(id);
            assertThat(l.abierto()).isTrue();
            assertThat(l.limiteVigente()).isAfter(OffsetDateTime.now());
            assertThat(l.porVencer()).isFalse();
        });
    }

    @Test
    @DisplayName(
            "Dado un reclamo sin contestar al que le queda menos de un día · Cuando se consulta su límite · Entonces figura por vencer y la alarma lo cuenta")
    void porVencer() {
        var id = reclamo();
        int antes = porVencerSegunLaAlarma();
        dslFixtura.execute(
                "UPDATE cumplimiento.reclamo_cliente SET plazo_respuesta = now() + interval '2 hours' WHERE id = ?",
                id);

        var limites = transaccion.execute(t -> atender.limites(List.of(id), como(ana)));

        assertThat(limites).singleElement().satisfies(l -> assertThat(l.porVencer())
                .isTrue());
        assertThat(porVencerSegunLaAlarma()).isEqualTo(antes + 1);
    }

    private int porVencerSegunLaAlarma() {
        return dslFixtura
                .fetchSingle("SELECT cuantos::int FROM aportes.fn_ops_reclamos_por_vencer(24)")
                .get(0, Integer.class);
    }
}
