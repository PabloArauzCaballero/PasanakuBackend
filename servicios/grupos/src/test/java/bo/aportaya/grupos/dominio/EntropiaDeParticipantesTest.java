package bo.aportaya.grupos.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.dominio.EntropiaDeParticipantes.Aporte;
import bo.aportaya.grupos.dominio.EntropiaDeParticipantes.Revelacion;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * l3l5 H1.S2.M7 · Compromiso-revelacion de las entropias de los participantes, en los tres niveles del contrato:
 * correcto, limite e invalido. Datos sinteticos y fijos.
 */
class EntropiaDeParticipantesTest {

    private static final UUID C1 = UUID.fromString("e3000000-0000-4000-8000-000000000031");
    private static final UUID C2 = UUID.fromString("e3000000-0000-4000-8000-000000000032");
    private static final UUID C3 = UUID.fromString("e3000000-0000-4000-8000-000000000033");
    private static final UUID AJENO = UUID.fromString("e3000000-0000-4000-8000-0000000000ff");
    private static final String SEMILLA = "semilla-sintetica-de-prueba-m7";

    private static SnapshotDeSorteo snapshot() {
        return new SnapshotDeSorteo(
                List.of(
                        new SnapshotDeSorteo.CupoCongelado(1, C1, null),
                        new SnapshotDeSorteo.CupoCongelado(2, C2, null),
                        new SnapshotDeSorteo.CupoCongelado(3, C3, null)),
                List.of(new SnapshotDeSorteo.PeriodoCongelado(
                        1, UUID.fromString("e3000000-0000-4000-8000-000000000021"), LocalDate.parse("2026-12-10"))),
                "monto=100.00\nmoneda=BOB");
    }

    private static Aporte honesto(UUID cupo, String valor, String nonce) {
        return new Aporte(
                cupo, EntropiaDeParticipantes.compromisoDe(valor, nonce), Optional.of(new Revelacion(valor, nonce)));
    }

    @Test
    @DisplayName(
            "correcto: tres cupos revelan, la entropia entra y DesempateSorteado.verifica lo comprueba sin cambios")
    void correcto() {
        var aportes = List.of(honesto(C1, "alfa", "n1"), honesto(C2, "beta", "n2"), honesto(C3, "gamma", "n3"));
        var cierre = EntropiaDeParticipantes.cerrar(aportes, snapshot());

        assertThat(cierre.omitidos()).isEmpty();
        assertThat(cierre.cuposQueAportaron()).containsExactly(C1, C2, C3);
        assertThat(cierre.entropias()).hasSize(4).first().isEqualTo(snapshot().entropia());

        var s = EntropiaDeParticipantes.sortear(SEMILLA, cierre, snapshot());
        assertThat(s.cuposEnOrden()).containsExactlyInAnyOrder(C1, C2, C3);
        assertThat(DesempateSorteado.verifica(
                        s.semilla(),
                        s.entropias(),
                        s.hashComprometido(),
                        snapshot().cuposEnOrden(),
                        s.cuposEnOrden()))
                .isTrue();
        // La entropia de los participantes cambia el compromiso: no es un adorno.
        assertThat(s.hashComprometido())
                .isNotEqualTo(DesempateSorteado.sortear(SEMILLA, snapshot()).hashComprometido());
    }

    @Test
    @DisplayName("correcto: el orden en que llegan los aportes no cambia el resultado")
    void ordenDeLlegada() {
        var a = List.of(honesto(C1, "alfa", "n1"), honesto(C2, "beta", "n2"));
        var b = List.of(honesto(C2, "beta", "n2"), honesto(C1, "alfa", "n1"));
        assertThat(EntropiaDeParticipantes.cerrar(b, snapshot()))
                .isEqualTo(EntropiaDeParticipantes.cerrar(a, snapshot()));
    }

    @Test
    @DisplayName(
            "limite: nadie revela -> el sorteo sigue con solo la entropia del snapshot y los omitidos quedan a la vista")
    void nadieRevela() {
        var aportes = List.of(
                new Aporte(C1, EntropiaDeParticipantes.compromisoDe("alfa", "n1"), Optional.empty()),
                new Aporte(C2, EntropiaDeParticipantes.compromisoDe("beta", "n2"), Optional.empty()));
        var cierre = EntropiaDeParticipantes.cerrar(aportes, snapshot());
        assertThat(cierre.cuposQueAportaron()).isEmpty();
        assertThat(cierre.omitidos()).containsExactly(C1, C2);
        assertThat(cierre.entropias()).containsExactly(snapshot().entropia());
        // Sin aportes de participantes el resultado coincide con el protocolo original: no se rompe lo ya publicado.
        assertThat(EntropiaDeParticipantes.sortear(SEMILLA, cierre, snapshot()))
                .isEqualTo(DesempateSorteado.sortear(SEMILLA, snapshot()));
    }

    @Test
    @DisplayName("limite: lista vacia de aportes y un solo cupo que revela")
    void vacioYUno() {
        assertThat(EntropiaDeParticipantes.cerrar(List.of(), snapshot()).entropias())
                .containsExactly(snapshot().entropia());
        var uno = EntropiaDeParticipantes.cerrar(List.of(honesto(C2, "beta", "n2")), snapshot());
        assertThat(uno.cuposQueAportaron()).containsExactly(C2);
    }

    @Test
    @DisplayName("invalido: revelar algo distinto de lo comprometido se omite, no entra ni traba el sorteo")
    void revelacionQueNoAbre() {
        var tramposo = new Aporte(
                C1, EntropiaDeParticipantes.compromisoDe("alfa", "n1"), Optional.of(new Revelacion("OTRO", "n1")));
        var cierre = EntropiaDeParticipantes.cerrar(List.of(tramposo, honesto(C2, "beta", "n2")), snapshot());
        assertThat(cierre.omitidos()).containsExactly(C1);
        assertThat(cierre.cuposQueAportaron()).containsExactly(C2);
        assertThat(cierre.entropias()).noneMatch(e -> e.contains("OTRO"));
    }

    @Test
    @DisplayName("invalido: cupo ajeno al plantel, cupo repetido, compromiso vacio y valor vacio")
    void rechazos() {
        assertThatThrownBy(() -> EntropiaDeParticipantes.cerrar(List.of(honesto(AJENO, "x", "n")), snapshot()))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("plantel");
        assertThatThrownBy(() -> EntropiaDeParticipantes.cerrar(
                        List.of(honesto(C1, "a", "n"), honesto(C1, "b", "m")), snapshot()))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("una sola");
        assertThatThrownBy(() -> new Aporte(C1, " ", Optional.empty())).isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> EntropiaDeParticipantes.compromisoDe("", "n")).isInstanceOf(ErrorDeDominio.class);
        assertThat(EntropiaDeParticipantes.abre(null, "a", "n")).isFalse();
        assertThat(EntropiaDeParticipantes.abre(EntropiaDeParticipantes.compromisoDe("a", "n"), "a", " "))
                .isFalse();
    }

    @Test
    @DisplayName("el compromiso es SHA-256 en hexadecimal minuscula y distingue valor de nonce")
    void formatoDelCompromiso() {
        var c = EntropiaDeParticipantes.compromisoDe("a", "b");
        assertThat(c).hasSize(64).matches("[0-9a-f]+");
        assertThat(EntropiaDeParticipantes.compromisoDe("a\nb", "c")).isNotEqualTo(c);
        assertThat(EntropiaDeParticipantes.compromisoDe("b", "a")).isNotEqualTo(c);
    }
}
