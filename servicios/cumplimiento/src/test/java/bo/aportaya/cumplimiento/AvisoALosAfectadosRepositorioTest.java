package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado.ConstanciaQueNoCorresponde;
import bo.aportaya.cumplimiento.aplicacion.AnotarAvisoAlAfectado.Resultado;
import bo.aportaya.cumplimiento.dominio.AlcanceDelIncidente;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos.Situacion;
import bo.aportaya.cumplimiento.dominio.PersonaAfectada;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Los bordes del aviso a los afectados: fallidos, repetidos, listas mal hechas, carrera, rastro y lo que impide la base. */
class AvisoALosAfectadosRepositorioTest extends BaseDeAfectados {

    @Test
    @DisplayName("limite · con un fallido lo cierran dos personas, y el conteo lo sigue mostrando; despues llega igual")
    void conUnFallido() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        rechaza("AP-CU55-08", () -> cerrar(incidente)); // el otro todavia esta en camino

        hora = hora.plus(Duration.ofHours(25));
        rechaza("AP-CU55-08", () -> cerrar(incidente)); // una sola no alcanza
        resolverCierre(
                incidente, pedirCierre(incidente, "No tiene canal ni responde", quienCarga), true, quienConfirma);
        cerrar(incidente); // ya notificado: no cambia nada

        var estado = estado(incidente, quienConfirma);
        assertThat(estado.situacion()).isEqualTo(Situacion.CON_FALLIDOS);
        assertThat(estado.conteo().sinEntregar()).isEqualTo(1);
        assertThat(estado.sePuedePedirElCierre()).isFalse();
        assertThat(eventos(incidente, "seguridad.titulares_notificados")).isEqualTo(1);
        assertThat(comoOperador(
                        () -> cu.personas(incidente, "SIN_ENTREGAR", Optional.empty(), 25, "127.0.0.1", quienConfirma)))
                .extracting(PersonaAfectada::usuarioId)
                .containsExactly(personas.get(1));

        assertThat(constancia(UUID.randomUUID(), incidente, personas.get(1))).isEqualTo(Resultado.ANOTADO);
        assertThat(situacion(incidente)).isEqualTo(Situacion.AVISADO);
        assertThat(eventos(incidente, "seguridad.titulares_notificados")).isEqualTo(1);
    }

    @Test
    @DisplayName("limite · la misma constancia dos veces, o dos constancias de la misma persona, cuentan una sola vez")
    void constanciaRepetida() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(2);
        resolver(incidente, cargar(incidente, personas), true, quienConfirma);
        UUID evento = UUID.randomUUID();

        assertThat(constancia(evento, incidente, personas.get(0))).isEqualTo(Resultado.ANOTADO);
        assertThat(constancia(evento, incidente, personas.get(0))).isEqualTo(Resultado.DUPLICADO);
        assertThat(constancia(UUID.randomUUID(), incidente, personas.get(0))).isEqualTo(Resultado.YA_CONSTABA);

        assertThat(estado(incidente, quienConfirma).conteo().avisados()).isEqualTo(1);
        assertThat(incidentes.notificadoEn(incidente)).isEmpty();
    }

    @Test
    @DisplayName("invalido · la constancia de quien no esta en una lista confirmada se rechaza y no deja marca")
    void constanciaAjena() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(1);
        UUID evento = UUID.randomUUID();
        cargar(incidente, personas);

        assertThatThrownBy(() -> constancia(evento, incidente, personas.get(0)))
                .isInstanceOf(ConstanciaQueNoCorresponde.class)
                .hasMessageNotContaining(personas.get(0).toString());
        assertThatThrownBy(() -> constancia(UUID.randomUUID(), incidente, fixtura.usuario()))
                .isInstanceOf(ConstanciaQueNoCorresponde.class);
        assertThatThrownBy(() -> constancia(UUID.randomUUID(), UUID.randomUUID(), personas.get(0)))
                .isInstanceOf(ConstanciaQueNoCorresponde.class);
        assertThat(contar("SELECT count(*) FROM cumplimiento.evento_consumido WHERE id_evento = ?", evento))
                .isZero();
    }

    @Test
    @DisplayName(
            "invalido · lista vacia, repetida, con alguien que no existe o que ya estaba, o con otra sin confirmar")
    void listasInvalidas() {
        UUID incidente = incidente(true);
        UUID persona = fixtura.usuario();
        rechaza("AP-CU55-05", () -> cargar(incidente, List.of()));
        rechaza("AP-CU55-05", () -> cargar(incidente, List.of(persona, persona)));
        rechaza("AP-CU55-05", () -> cargar(incidente, List.of(persona, UUID.randomUUID())));
        assertThat(situacion(incidente)).as("nada a medias").isEqualTo(Situacion.SIN_LISTA);

        UUID lista = cargar(incidente, List.of(persona));
        rechaza("AP-CU55-05", () -> cargar(incidente, personas(1)));
        resolver(incidente, lista, true, quienConfirma);
        rechaza("AP-CU55-05", () -> cargar(incidente, List.of(persona)));
        cargar(incidente, personas(1)); // aparecieron mas afectados
        rechaza("AP-CU55-03", () -> cargar(incidente(false), personas(1)));
        rechaza("AP-CU55-03", () -> cargar(UUID.randomUUID(), personas(1)));
        rechaza("AP-CU55-04", () -> cu.personas(incidente, "OTRA", Optional.empty(), 1, "127.0.0.1", quienCarga));
    }

    @Test
    @DisplayName("limite · descartar la propia no avisa a nadie y deja cargar a las mismas personas")
    void descartar() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(2);
        UUID lista = cargar(incidente, personas);

        resolver(incidente, lista, false, quienCarga);

        assertThat(eventos(incidente, "seguridad.titular_afectado")).isZero();
        assertThat(situacion(incidente)).isEqualTo(Situacion.SIN_LISTA);
        rechaza("AP-CU55-06", () -> resolver(incidente, lista, true, quienConfirma));
        UUID corregida = cargar(incidente, personas);
        rechaza("AP-CU55-06", () -> resolver(incidente(true), corregida, true, quienConfirma));
        resolver(incidente, corregida, true, quienConfirma);
        assertThat(eventos(incidente, "seguridad.titular_afectado")).isEqualTo(2);
    }

    @Test
    @DisplayName("limite · dos personas confirman a la vez: sale un solo aviso por afectado")
    void dosConfirmacionesALaVez() throws Exception {
        UUID incidente = incidente(true);
        UUID lista = cargar(incidente, personas(3));
        var otra = ComoElServicio.operador(contexto());
        var barrera = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var intentos = Stream.of(quienConfirma, otra)
                    .map(quien -> hilos.submit((Callable<Boolean>) () -> {
                        barrera.await();
                        try {
                            resolver(incidente, lista, true, quien);
                            return true;
                        } catch (ErrorDeNegocio perdio) {
                            return false;
                        }
                    }))
                    .toList();
            assertThat(List.of(intentos.get(0).get(), intentos.get(1).get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(eventos(incidente, "seguridad.titular_afectado")).isEqualTo(3);
    }

    @Test
    @DisplayName("lo marcado antes de esta regla, sin destinatarios, se muestra sin constancia de aviso")
    void sinConstancia() {
        UUID incidente = incidente(true);
        // Como quedo antes: la regla mira el cambio, asi que se escribe con el disparador apagado.
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute(
                    "ALTER TABLE cumplimiento.incidente_seguridad DISABLE TRIGGER tg_notificado_con_entregas");
            dslFixtura.execute(
                    "UPDATE cumplimiento.incidente_seguridad SET notificado_a_titulares_en = now() WHERE id = ?",
                    incidente);
            dslFixtura.execute(
                    "ALTER TABLE cumplimiento.incidente_seguridad ENABLE TRIGGER tg_notificado_con_entregas");
        });
        assertThat(situacion(incidente)).isEqualTo(Situacion.SIN_CONSTANCIA);
    }

    @Test
    @DisplayName("regla 90.2.7 · ver personas deja un rastro por cada una; ver cantidades, ninguno")
    void rastro() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(3).stream().sorted().toList();
        cargar(incidente, personas);
        situacion(incidente);
        assertThat(rastros(quienConfirma)).isZero();

        var primera = comoOperador(
                () -> cu.personas(incidente, "POR_CONFIRMAR", Optional.empty(), 2, "127.0.0.1", quienConfirma));
        var segunda = comoOperador(() -> cu.personas(
                incidente, "POR_CONFIRMAR", Optional.of(primera.get(1).usuarioId()), 2, "127.0.0.1", quienConfirma));

        assertThat(Stream.concat(primera.stream(), segunda.stream()).map(a -> a.usuarioId()))
                .containsExactlyInAnyOrderElementsOf(personas);
        assertThat(rastros(quienConfirma)).isEqualTo(3);
    }

    @Test
    @DisplayName("R-SEG-21 · la base: quien opera no puede escribir que a alguien le llego, ni moverlo despues")
    void soloElSistemaAnota() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(1);
        UUID lista = cargar(incidente, personas);
        String marcar =
                "UPDATE cumplimiento.titular_afectado SET avisado_en = now() WHERE lista_afectados_incidente_id = ?";
        assertThat(rechazaLaBase(marcar, lista)).as("sin confirmar").contains("R-SEG-21");
        resolver(incidente, lista, true, quienConfirma);
        assertThatThrownBy(() ->
                        comoOperador(() -> new Datos(dsl).conContexto(quienConfirma, d -> d.execute(marcar, lista))))
                .hasStackTraceContaining("R-SEG-21");
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        assertThat(rechazaLaBase(marcar, lista)).as("ya avisado").contains("R-SEG-21");
    }

    @Test
    @DisplayName(
            "invalido · el aviso por otro medio: futuro, anterior al incidente, a quien no corresponde o dos veces")
    void porOtroMedioInvalido() {
        UUID incidente = incidente(true);
        List<UUID> personas = personas(2);
        UUID lista = cargar(incidente, personas);
        rechaza("AP-CU55-09", () -> porOtroMedio(incidente, personas.get(0), Instant.now())); // sin confirmar
        resolver(incidente, lista, true, quienConfirma);
        rechaza("AP-CU55-09", () -> porOtroMedio(incidente, personas.get(0), hora)); // todavia en camino
        hora = Instant.now().plus(Duration.ofHours(25));
        rechaza("AP-CU55-09", () -> porOtroMedio(incidente, personas.get(0), hora.plusSeconds(1)));
        rechaza("AP-CU55-09", () -> porOtroMedio(incidente, personas.get(0), hora.minus(Duration.ofDays(3))));
        rechaza("AP-CU55-09", () -> porOtroMedio(incidente, fixtura.usuario(), hora));

        porOtroMedio(incidente, personas.get(0), hora);
        rechaza("AP-CU55-09", () -> porOtroMedio(incidente, personas.get(0), hora));
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.titular_afectado SET avisado_a_mano_medio = 'CARTA' WHERE usuario_id = ?",
                        personas.get(0)))
                .contains("R-SEG-21");
        // La constancia automatica que llega despues manda: esa persona deja de contarse aparte.
        constancia(UUID.randomUUID(), incidente, personas.get(0));
        assertThat(estado(incidente, quienCarga).conteo().porOtroMedio()).isZero();
        assertThat(estado(incidente, quienCarga).conteo().avisados()).isEqualTo(1);
        rechaza("AP-CU55-09", () -> porOtroMedio(incidente, personas.get(0), hora));
    }

    @Test
    @DisplayName("limite · los datos expuestos desde hoy, o sin saber desde cuando, se aceptan; desde manana, no")
    void desdeCuando() {
        UUID incidente = incidente(true);
        var tipos = List.of("CONTRASENA");
        LocalDate hoy = LocalDate.now(bo.aportaya.plataforma.dominio.Reloj.ZONA);
        rechaza(
                "AP-CU55-05",
                () -> comoOperador(() -> cu.cargar(
                        incidente,
                        personas(1),
                        new AlcanceDelIncidente(tipos, Optional.of(hoy.plusDays(1))),
                        quienCarga)));
        for (Optional<LocalDate> desde : List.of(Optional.of(hoy), Optional.<LocalDate>empty())) {
            var cargada = comoOperador(
                    () -> cu.cargar(incidente, personas(1), new AlcanceDelIncidente(tipos, desde), quienCarga));
            var leida = estado(incidente, quienConfirma).porConfirmar().orElseThrow();
            assertThat(leida.alcance()).as("lo que ve quien confirma").isEqualTo(cargada.alcance());
            resolver(incidente, cargada.listaId(), true, quienConfirma);
        }
        var conUnValor = new AlcanceDelIncidente(List.of("NOMBRE", "Ana Perez"), Optional.empty());
        rechaza("AP-CU55-05", () -> comoOperador(() -> cu.cargar(incidente, personas(1), conUnValor, quienCarga)));
    }
}
