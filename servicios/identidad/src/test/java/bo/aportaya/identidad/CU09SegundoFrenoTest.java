package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU09FrenarRecuperacionAsistida.Freno;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-09 §4b · un telefono robado con la sesion abierta frena una sola vez: la segunda pasa el caso a dos personas que
 * comprueban la identidad en vivo. Contra PostgreSQL real, con el rol del servicio.
 */
class CU09SegundoFrenoTest extends BaseDeRecuperacionAsistida {

    private Freno frena(Persona quien) {
        return servicio.execute(t -> freno.frenar(como(quien.id())));
    }

    private String estadoPara(Pedido p) {
        return ayuda.consultar(p.id(), p.credencial(), origen()).estado();
    }

    /** Uno cancelado y el siguiente, ya aprobado, frenado por segunda vez. */
    private Pedido frenadoDosVeces(Persona duenia) {
        enRevision(duenia);
        assertThat(frena(duenia))
                .extracting(Freno::frenadas, Freno::pasoAlEquipo)
                .containsExactly(1, false);
        Pedido p = aprobado(duenia);
        assertThat(frena(duenia))
                .extracting(Freno::frenadas, Freno::pasoAlEquipo)
                .containsExactly(1, true);
        return p;
    }

    @Test
    @DisplayName(
            "cuadre: el segundo freno no cancela, vuelve a revision sin firmas y solo avanza con dos comprobaciones en vivo")
    void pasaAlEquipo() {
        Persona duenia = persona();
        sesionAbierta(duenia.id());
        Pedido p = frenadoDosVeces(duenia);
        assertThat(estadoPara(p)).as("quien pidio sabe en que esta").isEqualTo("EN_VIVO");

        rechaza("AP-CU09-20", () -> verificar(p.id(), ana));
        enVivo = true;
        var visto = verificar(p.id(), ana);
        assertThat(visto.getEnVivoDesde()).isNotNull();
        assertThat(visto.getCorreoDeContacto()).as("para poder citarla").isEqualTo(p.correoNuevo());
        rechaza("AP-CU09-17", () -> aprobar(p.id(), ana));
        enVivo = false;
        rechaza("AP-CU09-20", () -> aprobar(p.id(), beto));
        enVivo = true;
        aprobar(p.id(), beto);
        assertThat(sesionesAbiertas(duenia.id()))
                .as("las sesiones viejas se cierran")
                .isZero();

        avanzar(ESPERA);
        var codigo = ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());
        assertThat(confirmar(codigo.pedidoId(), correo.ultimo().codigo(), CLAVE_NUEVA)
                        .exito())
                .isTrue();
    }

    @Test
    @DisplayName("rechaza · desde el segundo freno, esa sesion no lo alcanza, no ve como sigue y no recibe mas avisos")
    void elTelefonoViejoQuedaAfuera() {
        Persona duenia = persona();
        Pedido p = frenadoDosVeces(duenia);
        String avisos =
                """
                SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ?
                AND tipo = 'identidad.recuperacion_en_espera'
                """;
        long antes = cuantos(avisos, duenia.id());
        enVivo = true;
        verificar(p.id(), ana);
        aprobar(p.id(), beto);
        assertThat(frena(duenia))
                .extracting(Freno::frenadas, Freno::pasoAlEquipo)
                .containsExactly(0, false);
        assertThat(enEspera(duenia)).isEmpty();
        assertThat(cuantos(avisos, duenia.id())).isEqualTo((int) antes);
        assertThat(estadoPara(p)).isEqualTo("EN_ESPERA");
    }

    @Test
    @DisplayName("rechaza · el caso en vivo no se cierra solo: pasado el plazo avisa cada dia a quien supervisa")
    void noSeResuelveSolo() {
        Persona duenia = persona();
        Pedido p = frenadoDosVeces(duenia);
        UUID supervisor = quienSupervisa();
        avanzar(Duration.ofDays(6));
        trabajoDiario();
        assertThat(alarmas(duenia)).isZero();
        avanzar(Duration.ofDays(1).plusSeconds(1));
        trabajoDiario();
        trabajoDiario();
        assertThat(alarmas(duenia)).as("una por dia, no una por corrida").isEqualTo(1);
        assertThat(cuantos(
                        """
                        SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ?
                        AND payload::text LIKE '%RECUPERACION_ASISTIDA_SIN_RESOLVER%' AND payload::text LIKE '%' || ? || '%'
                        """,
                        duenia.id(), supervisor.toString()))
                .isEqualTo(1);
        avanzar(Duration.ofDays(1));
        trabajoDiario();
        assertThat(alarmas(duenia)).isEqualTo(2);
        assertThat(estadoPara(p)).isEqualTo("EN_VIVO");
    }

    @Test
    @DisplayName("cuadre: quien pidio y quien freno saben hasta cuando tiene el equipo y cuantas personas faltan verla")
    void sabenHastaCuando() {
        Persona duenia = persona();
        enRevision(duenia);
        assertThat(frena(duenia).resuelvenAntesDe()).isNull();
        Pedido p = aprobado(duenia);
        var plazo = ahora().plusDays(7);
        assertThat(frena(duenia).resuelvenAntesDe()).isEqualTo(plazo);
        var visto = ayuda.consultar(p.id(), p.credencial(), origen());
        assertThat(visto.resuelvenAntesDe().toInstant()).isEqualTo(plazo.toInstant());
        assertThat(visto.comprobacionesQueFaltan()).isEqualTo(2);
        enVivo = true;
        verificar(p.id(), ana);
        assertThat(ayuda.consultar(p.id(), p.credencial(), origen()).comprobacionesQueFaltan())
                .isEqualTo(1);
    }

    private void trabajoDiario() {
        vencimiento.ejecutar(
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
    }

    private int alarmas(Persona duenia) {
        return cuantos(
                """
                SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ?
                AND payload::text LIKE '%RECUPERACION_ASISTIDA_SIN_RESOLVER%'
                """,
                duenia.id());
    }

    private UUID quienSupervisa() {
        UUID supervisor = persona().id();
        siembra.execute(
                """
                INSERT INTO identidad.rol (codigo, nombre, ambito) SELECT 'OFICIAL_CUMPLIMIENTO', 'Oficial', 'GLOBAL'
                WHERE NOT EXISTS (SELECT 1 FROM identidad.rol WHERE codigo = 'OFICIAL_CUMPLIMIENTO')
                """);
        siembra.execute(
                """
                INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, otorgada_por, otorgada_en)
                SELECT ?, id, 'GLOBAL', ?, now() FROM identidad.rol WHERE codigo = 'OFICIAL_CUMPLIMIENTO'
                """,
                supervisor,
                ana);
        return supervisor;
    }

    private String abre(Persona quien) {
        try {
            servicio.execute(t -> stepUp.abrir("RETIRO", como(quien.id())));
            return "OK";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    @Test
    @DisplayName("rechaza · el codigo que ya habia salido muere con el segundo freno")
    void muereElCodigo() {
        Persona duenia = persona();
        enRevision(duenia);
        frena(duenia);
        Pedido p = aprobado(duenia);
        avanzar(ESPERA);
        var codigo = ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen());
        String recibido = correo.ultimo().codigo();
        assertThat(frena(duenia).pasoAlEquipo()).isTrue();
        assertThat(confirmar(codigo.pedidoId(), recibido, CLAVE_NUEVA).exito()).isFalse();
        rechaza("AP-CU09-15", () -> ayuda.pedirCodigoFinal(p.id(), p.credencial(), origen()));
    }

    @Test
    @DisplayName(
            "rechaza · tras un rechazo en vivo la via sin sesion queda cerrada, con la misma respuesta, hasta reabrirla")
    void viaCerrada() {
        Persona duenia = persona();
        Pedido p = frenadoDosVeces(duenia);
        Pedido enParalelo = enRevision(duenia);
        servicio.execute(t -> equipo.rechazar(p.id(), "No se presento a la cita", operador(ana)));
        assertThat(estadoPara(enParalelo)).as("los demas se cierran").isEqualTo("VENCIDA");

        Pedido ignorado = enRevision(duenia);
        assertThat(estadoPara(ignorado)).as("quien pide no se entera").isEqualTo("EN_REVISION");
        assertThat(ids()).as("el equipo no lo ve").doesNotContain(ignorado.id());

        rechaza("AP-CU09-20", () -> reabrir(p, beto, false));
        rechaza("AP-CU09-09", () -> reabrir(p, duenia.id(), true));
        assertThat(reabrir(p, beto, true).getViaCerrada()).isFalse();
        assertThat(reabrir(p, beto, true).getViaCerrada())
                .as("repetirlo es igual")
                .isFalse();
        assertThat(cuantos(
                        "SELECT count(*) FROM identidad.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                        duenia.id(),
                        "identidad.persona_clave_asistida_via_reabierta"))
                .isEqualTo(1);
        assertThat(estadoPara(enRevision(duenia))).isEqualTo("EN_VIVO");
    }

    private bo.aportaya.identidad.web.generado.modelo.RecuperacionAsistida reabrir(
            Pedido p, UUID quien, boolean vista) {
        return servicio.execute(
                t -> equipo.reabrir(p.id(), "La vi en la oficina con su carnet", vista, "evidencia", operador(quien)));
    }

    @Test
    @DisplayName(
            "rechaza · empezar otro pedido no saltea la comprobacion en vivo; pasados noventa dias, vuelve a empezar")
    void empezarDeNuevoNoLoSaltea() {
        Persona duenia = persona();
        frenadoDosVeces(duenia);
        Pedido otro = enRevision(duenia);
        assertThat(estadoPara(otro)).isEqualTo("EN_VIVO");
        rechaza("AP-CU09-20", () -> verificar(otro.id(), ana));
        avanzar(Duration.ofDays(91));
        trabajoDiario();
        Pedido lejano = enRevision(duenia);
        assertThat(estadoPara(lejano))
                .as("la memoria no la renueva quien insiste")
                .isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName("concurrencia: dos toques a la vez sobre el mismo boton cancelan una vez, no pasan el caso al equipo")
    void dosToques() throws Exception {
        Persona duenia = persona();
        Pedido p = aprobado(duenia);
        var largada = new CyclicBarrier(2);
        Callable<Freno> toque = () -> {
            largada.await();
            return frena(duenia);
        };
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var r = hilos.invokeAll(java.util.List.of(toque, toque));
            assertThat(java.util.List.of(r.get(0).get(), r.get(1).get()))
                    .containsExactlyInAnyOrder(new Freno(1, false, null), new Freno(0, false, null));
        }
        assertThat(estadoPara(p)).isEqualTo("FRENADA");
    }

    @Test
    @DisplayName("rechaza R-SEG-30 · la base no deja verificar uno frenado dos veces sin la comprobacion en vivo")
    void laBaseLoExige() {
        Pedido p = frenadoDosVeces(persona());
        assertThatThrownBy(() -> siembra.execute(
                        """
                        UPDATE identidad.recuperacion_asistida SET estado = 'VERIFICADA', verificada_por = ?,
                        verificada_en = now(), motivo_verificacion = 'x' WHERE id = ?
                        """,
                        ana,
                        p.id()))
                .hasMessageContaining("ck_recuperacion_asistida_en_vivo");
    }

    private int sesionesAbiertas(UUID usuario) {
        return cuantos("SELECT count(*) FROM identidad.sesion WHERE usuario_id = ? AND revocada_en IS NULL", usuario);
    }

    private static void sesionAbierta(UUID usuario) {
        UUID dispositivo = UUID.randomUUID();
        siembra.execute(
                """
                INSERT INTO identidad.dispositivo (id, usuario_id, huella, plataforma, modelo, version_app, es_confiable,
                ultimo_uso_en) VALUES (?, ?, ?, 'ANDROID', 'prueba', '1.0.0', false, now())
                """,
                dispositivo,
                usuario,
                "h-" + dispositivo);
        siembra.execute(
                """
                INSERT INTO identidad.sesion (id, usuario_id, dispositivo_id, iniciada_en, ultima_actividad_en, expira_en,
                ip_origen) VALUES (gen_random_uuid(), ?, ?, now(), now(), now() + interval '1 day', '127.0.0.1')
                """,
                usuario,
                dispositivo);
    }
}
