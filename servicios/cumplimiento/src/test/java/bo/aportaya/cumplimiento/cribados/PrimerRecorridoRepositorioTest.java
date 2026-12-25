package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado.Conflicto;
import bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas;
import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPersonas;
import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl;
import bo.aportaya.cumplimiento.cribados.infraestructura.ConsumidorDeVerificacionesKafka;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-UIF-25 · a quien ya operaba primero se lo cuenta; frenar lo deciden dos personas y se aplica de a tandas. SINTETICO. */
class PrimerRecorridoRepositorioTest extends BaseDeCribados {

    private DoblesDelCribado fuentes;
    private ControlDePersonas decision;

    @BeforeEach
    void soloCuenta() {
        fuentes = new DoblesDelCribado();
        dslFixtura.execute("DELETE FROM cumplimiento.persona_por_cribar");
        controlEncendido(false);
        decision = new ControlDePersonas(new Datos(dslServicio), control, bitacora, Reloj.delSistema());
    }

    @AfterAll
    static void comoEstaba() {
        controlEncendido(true);
    }

    private CribarPersonas cribado(int porTanda) {
        return new CribarPersonas(
                new Datos(dslServicio),
                transaccion,
                new CribadosRepositorio(),
                new PersonasPorCribarRepositorio(),
                freno,
                frenos,
                bitacora,
                control,
                new FuenteDeListasDoble(true, "P-" + UUID.randomUUID(), "Persona Sintetica Listada|1234567 LP"),
                fuentes,
                fuentes,
                Reloj.delSistema(),
                "",
                0.9,
                porTanda,
                50);
    }

    private UUID persona(String nombre, String documento) {
        UUID id = usuario();
        fuentes.persona(id, nombre, documento, null);
        return id;
    }

    private boolean aprobada(UUID persona, Instant cuando) {
        return aprobada(persona, cuando, "");
    }

    /** {@code primera}: el instante de su primera aprobacion, como lo dice kyc. */
    private boolean aprobada(UUID persona, Instant cuando, String primera) {
        return oyente().procesar(
                        UUID.randomUUID(),
                        cuando,
                        "{\"decision\":\"APROBADA\",\"usuarioId\":\"%s\",\"verificacionId\":\"%s\",\"primeraAprobacionEn\":\"%s\"}"
                                .formatted(persona, UUID.randomUUID(), primera));
    }

    private ConsumidorDeVerificacionesKafka oyente() {
        return new ConsumidorDeVerificacionesKafka(
                new Datos(dslServicio),
                transaccion,
                new PersonasPorCribarRepositorio(),
                freno,
                control,
                Reloj.delSistema());
    }

    private static boolean frenada(UUID persona) {
        return dslFixtura
                .fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM cumplimiento.freno_de_salidas WHERE usuario_id = ? AND liberado_en IS NULL)",
                        persona)
                .get(0, Boolean.class);
    }

    private SituacionDelControl vista() {
        return transaccion.execute(t -> decision.ver(oficial(usuario())));
    }

    private void proponer(UUID quien) {
        transaccion.executeWithoutResult(t -> decision.proponer("revisado con la direccion", oficial(quien)));
    }

    private void aprobar(UUID quien) {
        transaccion.executeWithoutResult(t -> decision.aprobar("revisado con la direccion", oficial(quien)));
    }

    @Test
    @DisplayName(
            "solo cuenta; lo proponen y aprueban dos personas; entonces frena a las fuertes, de a tandas y una vez")
    void deContarAAplicar() {
        UUID una = persona("Persona Sintetica Listada", "1234567 LP");
        UUID otra = persona("Alguien Mas", "1234567 LP");
        UUID aRevisar = persona("Persona Sintetica Listada", "5555555 SC");
        int antes = vista().conteo().fuertes();
        var recorrido = cribado(1);
        recorrido.todas();
        assertThat(vista().conteo().fuertes()).isEqualTo(antes + 2);
        assertThat(recorrido.aplicar()).as("sin el visto no aplica nada").isZero();
        assertThat(frenada(una)).isFalse();

        UUID primera = usuario();
        proponer(primera);
        assertThatThrownBy(() -> aprobar(primera)).isInstanceOf(Conflicto.class).hasMessageContaining("otra persona");
        assertThatThrownBy(() -> proponer(usuario())).isInstanceOf(Conflicto.class);
        assertThat(frenada(una)).isFalse();
        aprobar(usuario());

        assertThat(recorrido.aplicar()).isGreaterThanOrEqualTo(2);
        assertThat(frenada(una)).isTrue();
        assertThat(frenada(otra)).isTrue();
        assertThat(frenada(aRevisar)).isFalse();
        assertThat(recorrido.aplicar()).as("repetirlo no frena a nadie mas").isZero();
    }

    @Test
    @DisplayName(
            "a quien se da de alta con el control encendido se lo controla siempre; una aprobacion anterior no frena")
    void corte() {
        UUID deAntes = persona("Alguien Que Ya Operaba", "7777777 LP");
        UUID nueva = persona("Alguien Nuevo", "8888888 LP");
        assertThat(aprobada(deAntes, Instant.now().minusSeconds(3 * 86_400))).isFalse();
        assertThat(frenada(deAntes)).isFalse();
        assertThat(aprobada(nueva, Instant.now())).isTrue();
        assertThat(frenada(nueva)).isTrue();
        assertThat(vista().conteo().esperando()).isEqualTo(1);
        assertThat(vista().conteo().esperandoDesde()).isPresent();
        cribado(200).pedidas();
        assertThat(frenada(nueva)).isFalse();
    }

    @Test
    @DisplayName("quien ya operaba y renueva su identidad se criba y se cuenta, pero no se la frena; alguien nuevo si")
    void renovacion() {
        Instant hace400Dias = Instant.now().minusSeconds(400L * 86_400);
        // Una llego con el aviso viejo; de la otra ese aviso se perdio con el control apagado y lo dice kyc.
        UUID conAviso = persona("Persona Sintetica Listada", "5555555 SC");
        UUID sinAviso = persona("Persona Sintetica Listada", "6666666 SC");
        UUID limpia = persona("Alguien Que Ya Operaba", "7777777 LP");
        UUID fuerte = persona("Persona Sintetica Listada", "1234567 LP");
        UUID nueva = persona("Persona Sintetica Listada", "8888888 SC");
        aprobada(conAviso, hace400Dias);
        cribado(200).todas();
        for (UUID p : java.util.List.of(limpia, fuerte, sinAviso)) {
            assertThat(aprobada(p, Instant.now(), hace400Dias.toString())).isTrue();
            assertThat(frenada(p)).isFalse();
        }
        assertThat(aprobada(conAviso, Instant.now())).isTrue();
        assertThat(aprobada(nueva, Instant.now())).isTrue();
        assertThat(frenada(conAviso)).isFalse();
        assertThat(frenada(nueva)).as("es un alta").isTrue();
        cribado(200).pedidas();
        for (UUID p : java.util.List.of(conAviso, sinAviso, limpia, fuerte)) {
            assertThat(frenada(p)).as("solo cuenta").isFalse();
        }
        assertThat(frenada(nueva))
                .as("alta con una coincidencia, aunque sea debil")
                .isTrue();

        controlEncendido(true);
        aprobada(fuerte, Instant.now(), hace400Dias.toString());
        aprobada(sinAviso, Instant.now(), hace400Dias.toString());
        cribado(200).pedidas();
        assertThat(frenada(fuerte)).as("fuerte, y ya se aplica").isTrue();
        assertThat(frenada(sinAviso)).as("debil: sigue operando").isFalse();
    }

    @Test
    @DisplayName("pacto: el aviso tal como lo manda kyc se entiende, y una renovacion no frena")
    void pactoConKyc() throws Exception {
        String archivo = "contratos/pactos/kyc-cumplimiento-verificacion-resuelta.json";
        var raiz = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isRegularFile(raiz.resolve(archivo))) {
            raiz = raiz.getParent();
        }
        var ejemplo = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(raiz.resolve(archivo).toFile())
                .get("ejemplo");
        UUID persona = UUID.fromString(ejemplo.get("usuarioId").asText());
        fuentes.persona(persona, "Alguien Que Ya Operaba", "7777777 LP", null);
        assertThat(oyente().procesar(UUID.randomUUID(), Instant.now(), ejemplo.toString()))
                .isTrue();
        assertThat(frenada(persona)).isFalse();
    }

    @Test
    @DisplayName("concurrencia: una coincidencia que se descarta mientras se aplica el control no queda frenada")
    void descartadaMientrasSeAplica() throws Exception {
        UUID persona = persona("Persona Sintetica Listada", "1234567 LP");
        cribado(200).todas();
        UUID suyo = dslFixtura
                .fetchOne("SELECT id FROM cumplimiento.cribado_contraparte WHERE usuario_id = ?", persona)
                .get(0, UUID.class);
        controlEncendido(true);
        UUID oficial = usuario();
        try (var hilos = Executors.newSingleThreadExecutor()) {
            var aplicando = transaccion.execute(t -> {
                resolver.ejecutar(suyo, "DESCARTADA", "homonimo sin relacion", oficial(oficial));
                var otro = hilos.submit(() -> cribado(200).aplicar());
                esperarBloqueado();
                return otro;
            });
            aplicando.get();
        }
        assertThat(frenada(persona)).isFalse();
    }

    /** Hasta que la otra transaccion este esperando un candado. */
    private static void esperarBloqueado() {
        long limite = System.nanoTime() + java.time.Duration.ofSeconds(10).toNanos();
        while (dslFixtura
                        .fetchOne("SELECT count(*)::int FROM pg_stat_activity WHERE wait_event_type = 'Lock'")
                        .get(0, Integer.class)
                == 0) {
            assertThat(System.nanoTime()).as("nadie espero").isLessThan(limite);
            Thread.onSpinWait();
        }
    }

    @Test
    @DisplayName(
            "apagado no propone, y al volver a encenderlo el corte es nuevo; ya aplicado, la base no deja volver atras")
    void apagadoYVuelta() {
        cribado(200).todas();
        var servicio = bo.aportaya.plataforma.dominio.ContextoSesion.deSistema(
                UUID.randomUUID(),
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
        transaccion.executeWithoutResult(t -> decision.alArrancar(false, true, servicio));
        assertThat(vista().estado().orElseThrow().desde()).isEmpty();
        assertThatThrownBy(() -> proponer(usuario())).isInstanceOf(Conflicto.class);
        UUID conElApagado = persona("Persona Sintetica Listada", "5555555 SC");
        assertThat(aprobada(conElApagado, Instant.now())).isFalse();
        assertThat(frenada(conElApagado)).as("apagado no frena a nadie").isFalse();
        var antes = java.time.OffsetDateTime.now().minusSeconds(1);
        transaccion.executeWithoutResult(t -> decision.alArrancar(true, true, servicio));
        assertThat(vista().estado().orElseThrow().desde().orElseThrow()).isAfter(antes);
        assertThat(aprobada(conElApagado, Instant.now()))
                .as("renueva: se criba")
                .isTrue();
        assertThat(frenada(conElApagado))
                .as("ya operaba, aunque kyc no diga desde cuando")
                .isFalse();
        proponer(usuario());
        aprobar(usuario());
        transaccion.executeWithoutResult(t -> decision.alArrancar(true, true, servicio));
        assertThat(vista().estado().orElseThrow().aplica())
                .as("reiniciar no lo cambia")
                .isTrue();
        assertThatThrownBy(
                        () -> dslFixtura.execute(
                                "UPDATE cumplimiento.control_de_personas SET modo = 'SOLO_CUENTA', aprobado_por = NULL, aprobado_en = NULL"))
                .hasMessageContaining("R-UIF-25");
    }

    @Test
    @DisplayName("concurrencia: las altas y el recorrido de la lista sobre las mismas personas, a la vez, no se traban")
    void aLaVez() throws Exception {
        controlEncendido(true);
        for (int i = 0; i < 30; i++) {
            UUID p = persona("Persona Sintetica Listada", "1234567 LP");
            aprobada(p, Instant.now());
        }
        var recorrido = cribado(200);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            Callable<Integer> altas = recorrido::pedidas;
            Callable<Integer> lista = recorrido::todas;
            for (var f : hilos.invokeAll(java.util.List.of(altas, lista))) {
                assertThat(f.get()).isEqualTo(30);
            }
        }
    }
}
