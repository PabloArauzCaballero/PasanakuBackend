package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.AtenderDerechosDeDatos.Cursor;
import bo.aportaya.auditoria.dominio.RespuestaFija;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** R-SEG-23 · quien puede contestar, las dos firmas de un borrado y lo que la base no deja pasar. */
class AtenderDerechosRepositorioTest extends BaseDeDerechos {

    private static final LocalDate AYER = LocalDate.now().minusDays(1);

    @Test
    @DisplayName(
            "rechaza que una misma persona proponga y confirme, y que alguien atienda su propio pedido (AP-CU07-06)")
    void mismaPersona() {
        var s = pedir("CANCELACION");
        proponer(s.id(), AYER, una);
        assertThat(codigoDe(() -> confirmar(s.id(), una))).isEqualTo("AP-CU07-06");
        assertThat(codigoDe(() -> hacer(() -> atenderCU.descartarBorrado(s.id(), una))))
                .isEqualTo("AP-CU07-06");
        assertThat(plan(s.id())).isEqualTo("[]");

        var propio = pedir(una, "ACCESO", UUID.randomUUID());
        assertThat(codigoDe(() -> responder(propio.id(), RespuestaFija.CUMPLIDO, una)))
                .isEqualTo("AP-CU07-06");
        assertThat(hacer(() -> atenderCU.abrir(propio.id(), una, "127.0.0.1")).esPropia())
                .isTrue();
    }

    @Test
    @DisplayName(
            "un pedido de borrar no se contesta como cumplido, ni por el servicio ni por la base (AP-CU07-07, R-SEG-23)")
    void noSeDaPorCumplido() {
        var s = pedir("CANCELACION");
        assertThat(codigoDe(() -> responder(s.id(), RespuestaFija.CUMPLIDO, una)))
                .isEqualTo("AP-CU07-07");
        assertThat(codigoDe(() -> responder(s.id(), RespuestaFija.EN_PARTE_POR_LEY, una)))
                .isEqualTo("AP-CU07-07");
        proponer(s.id(), AYER, una);
        confirmar(s.id(), otra);
        String cerrar = "UPDATE auditoria.solicitud_datos_personales SET estado = '%s' WHERE id = '%s'";
        assertThat(rechazaLaBase(cerrar.formatted("ATENDIDA", s.id()))).contains("R-SEG-23");
        assertThat(rechazaLaBase(cerrar.formatted("PARCIAL", s.id()))).contains("R-SEG-23");
        assertThat(rechazaLaBase(cerrar.formatted("RECHAZADA", s.id()))).contains("R-SEG-23");

        // Con la constancia de que se ejecuto, si.
        dslFixtura.execute(
                "UPDATE auditoria.proceso_anonimizacion SET estado = 'EJECUTADO', ejecutado_en = now() WHERE solicitud_id = ?",
                s.id());
        assertThat(rechazaLaBase(cerrar.formatted("PARCIAL", s.id()))).isEmpty();
    }

    @Test
    @DisplayName(
            "un pedido de borrar se puede rechazar con su motivo; con un borrado propuesto, primero hay que descartarlo")
    void rechazarBorrado() {
        var s = pedir("CANCELACION");
        proponer(s.id(), AYER, una);
        assertThat(codigoDe(() -> responder(s.id(), RespuestaFija.CUENTA_CON_PENDIENTES, otra)))
                .isEqualTo("AP-CU07-07");
        hacer(() -> atenderCU.descartarBorrado(s.id(), otra));
        assertThat(responder(s.id(), RespuestaFija.CUENTA_CON_PENDIENTES, otra).estado())
                .isEqualTo("RECHAZADA");
        assertThat(codigoDe(() -> responder(s.id(), RespuestaFija.CUENTA_CON_PENDIENTES, otra)))
                .isEqualTo("AP-CU07-05");
        assertThat(codigoDe(() -> responder(UUID.randomUUID(), RespuestaFija.CUENTA_CON_PENDIENTES, otra)))
                .isEqualTo("AP-CU07-05");
    }

    @Test
    @DisplayName("solo se propone borrar en un pedido de borrar, y con una fecha que ya paso (AP-CU07-07)")
    void proponerDondeCorresponde() {
        var acceso = pedir("ACCESO");
        assertThat(codigoDe(() -> proponer(acceso.id(), AYER, una))).isEqualTo("AP-CU07-07");
        var s = pedir("CANCELACION");
        assertThat(codigoDe(() -> proponer(s.id(), LocalDate.now().plusDays(2), una)))
                .isEqualTo("AP-CU07-07");
        proponer(s.id(), AYER, una);
        assertThat(codigoDe(() -> proponer(s.id(), AYER, otra))).isEqualTo("AP-CU07-05");
    }

    @Test
    @DisplayName(
            "la base protege lo pedido y las dos firmas: ni el servicio ni el dueno quitan una confirmacion, cambian el pedido o lo borran (R-SEG-23)")
    void laBaseProtegeLasFirmas() {
        var s = pedir("CANCELACION");
        proponer(s.id(), AYER, una);
        confirmar(s.id(), otra);
        for (String cambio : List.of(
                "borrado_confirmado_por = NULL, borrado_confirmado_en = NULL",
                "borrado_motivo = 'otro motivo cualquiera'",
                "ultima_actividad = current_date - 900",
                "tipo = 'ACCESO'",
                "descripcion = 'otra cosa distinta'",
                "usuario_id = '%s'".formatted(una.usuarioId()),
                "clave_idempotencia = gen_random_uuid()",
                "recibida_en = now() - interval '1 year'",
                "fecha_limite_legal = now() + interval '1 year'",
                "estado = 'RECHAZADA', respuesta_fija = 'CUENTA_CON_PENDIENTES'")) {
            String sql = "UPDATE auditoria.solicitud_datos_personales SET %s WHERE id = '%s'".formatted(cambio, s.id());
            assertThat(rechazaLaBase(sql)).as("dueno: %s", cambio).contains("R-SEG-23");
            assertThatThrownBy(() -> hacer(() -> new Datos(dsl).conContexto(una, d -> d.execute(sql))))
                    .as("servicio: %s", cambio)
                    .hasMessageContaining("R-SEG-23");
        }
        assertThat(rechazaLaBase("DELETE FROM auditoria.solicitud_datos_personales WHERE id = '%s'".formatted(s.id())))
                .contains("R-SEG-23");
        var acceso = pedir("ACCESO");
        assertThat(rechazaLaBase("UPDATE auditoria.solicitud_datos_personales SET estado = 'ATENDIDA' WHERE id = '%s'"
                        .formatted(acceso.id())))
                .as("sin texto fijo no se cierra")
                .contains("R-SEG-23");
    }

    @Test
    @DisplayName(
            "a quien pide ver sus datos se le dice lo mismo, haya o no algo reservado, y la nota interna no le llega")
    void mismaRespuestaParaTodos() {
        var conCaso = sesion(fixtura.usuario(), "PARTICIPANTE");
        var sinCaso = sesion(fixtura.usuario(), "PARTICIPANTE");
        for (String tipo : List.of("ACCESO", "PORTABILIDAD")) {
            var textos = new java.util.HashSet<String>();
            for (var quien : List.of(conCaso, sinCaso)) {
                var s = pedir(quien, tipo, UUID.randomUUID());
                assertThat(codigoDe(() -> responder(s.id(), RespuestaFija.EN_PARTE_POR_LEY, una)))
                        .as("«en parte por ley» ya diria que hay algo")
                        .isEqualTo("AP-CU07-07");
                assertThat(codigoDe(() -> responder(s.id(), RespuestaFija.POR_LEY, una)))
                        .isEqualTo("AP-CU07-07");
                responder(s.id(), RespuestaFija.CUMPLIDO, una);
                var mio = hacer(() -> derechosCU.mios(quien)).pedidos().stream()
                        .filter(p -> p.id().equals(s.id()))
                        .findFirst()
                        .orElseThrow();
                textos.add(mio.respuesta().orElseThrow());
            }
            assertThat(textos).hasSize(1).allSatisfy(t -> assertThat(t).contains("a todas las personas"));
        }
    }

    @Test
    @DisplayName("quien trabaja aca y pidio lo suyo no ve la propuesta, su motivo ni lo que se guardaria")
    void laPropuestaNoSeLeMuestra() {
        var propio = pedir(una, "CANCELACION", UUID.randomUUID());
        proponer(propio.id(), AYER, otra);
        var d = hacer(() -> atenderCU.abrir(propio.id(), una, "127.0.0.1"));
        assertThat(d.esPropia()).isTrue();
        assertThat(d.retenidasPorLey()).isEmpty();
    }

    @Test
    @DisplayName("la persona lee su pedido y no lo puede tocar; otra persona ni lo ve")
    void laPersonaNoEscribe() {
        var s = pedir("ACCESO");
        String cambio = "UPDATE auditoria.solicitud_datos_personales SET estado = 'ATENDIDA' WHERE id = ?";
        assertThat(comoSesion(persona, cambio, s.id())).isZero();
        assertThat(comoSesion(sesion(fixtura.usuario(), "PARTICIPANTE"), cambio, s.id()))
                .isZero();
        assertThat(codigoDe(() ->
                        hacer(() -> atenderCU.abrir(s.id(), sesion(fixtura.usuario(), "PARTICIPANTE"), "127.0.0.1"))))
                .isEqualTo("AP-CU07-05");
    }

    @Test
    @DisplayName("la cola va por vencimiento, de a paginas, sin repetir ni saltear, y separa abiertas de cerradas")
    void cola() {
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 5; i++) {
            ids.add(pedir(sesion(fixtura.usuario(), "PARTICIPANTE"), "OPOSICION", UUID.randomUUID())
                    .id());
        }
        responder(ids.getFirst(), RespuestaFija.CUMPLIDO, una);
        var vistas = new ArrayList<SolicitudDeDatos>();
        Optional<Cursor> desde = Optional.empty();
        do {
            var actual = desde;
            var pagina = hacer(() -> atenderCU.cola(true, actual, 2, una));
            vistas.addAll(pagina.items());
            desde = pagina.proximo();
        } while (desde.isPresent());
        assertThat(vistas)
                .extracting(SolicitudDeDatos::id)
                .doesNotHaveDuplicates()
                .containsAll(ids.subList(1, 5));
        assertThat(vistas).extracting(SolicitudDeDatos::id).doesNotContain(ids.getFirst());
        assertThat(vistas).isSortedAccordingTo(java.util.Comparator.comparing(SolicitudDeDatos::limite));
        assertThat(hacer(() -> atenderCU.cola(false, Optional.empty(), 100, una))
                        .items())
                .extracting(SolicitudDeDatos::id)
                .contains(ids.getFirst());
    }

    @RepeatedTest(5)
    @DisplayName("dos personas a la vez: una sola confirma, una sola contesta")
    void aLaVez() throws Exception {
        var borrar = pedir("CANCELACION");
        proponer(borrar.id(), AYER, una);
        var tercera = sesion(fixtura.usuario(), "BACKOFFICE");
        assertThat(juntas(() -> confirmar(borrar.id(), otra), () -> confirmar(borrar.id(), tercera)))
                .containsExactlyInAnyOrder("sin rechazo", "AP-CU07-05");
        assertThat(plan(borrar.id())).contains("PLANIFICADO").doesNotContain(",");
        var acceso = pedir("ACCESO");
        assertThat(juntas(
                        () -> responder(acceso.id(), RespuestaFija.CUMPLIDO, una),
                        () -> responder(acceso.id(), RespuestaFija.NO_ES_SOBRE_DATOS, otra)))
                .containsExactlyInAnyOrder("sin rechazo", "AP-CU07-05");
    }

    private static int comoSesion(ContextoSesion quien, String sql, UUID id) {
        return hacer(() -> new Datos(dsl).conContexto(quien, d -> d.execute(sql, id)));
    }

    private static List<String> juntas(Runnable a, Runnable b) throws Exception {
        var largada = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var tareas = new ArrayList<Future<String>>();
            for (var accion : List.of(a, b)) {
                tareas.add(hilos.submit(() -> {
                    largada.await(20, TimeUnit.SECONDS);
                    return codigoDe(accion::run);
                }));
            }
            var salidas = new ArrayList<String>();
            for (var tarea : tareas) {
                salidas.add(tarea.get(60, TimeUnit.SECONDS));
            }
            return salidas;
        }
    }
}
