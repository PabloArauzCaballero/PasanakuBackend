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
        return new ConsumidorDeVerificacionesKafka(
                        new Datos(dslServicio),
                        transaccion,
                        new PersonasPorCribarRepositorio(),
                        freno,
                        control,
                        Reloj.delSistema())
                .procesar(
                        UUID.randomUUID(),
                        cuando,
                        "{\"decision\":\"APROBADA\",\"usuarioId\":\"%s\",\"verificacionId\":\"%s\"}"
                                .formatted(persona, UUID.randomUUID()));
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
        var antes = java.time.OffsetDateTime.now().minusSeconds(1);
        transaccion.executeWithoutResult(t -> decision.alArrancar(true, true, servicio));
        assertThat(vista().estado().orElseThrow().desde().orElseThrow()).isAfter(antes);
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
