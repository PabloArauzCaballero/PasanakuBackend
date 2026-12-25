package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU63Acordar;
import bo.aportaya.grupos.aplicacion.InterruptoresDeGrupos;
import bo.aportaya.grupos.infraestructura.AcuerdoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Condicion 185 · con el interruptor como viene, ni una disolucion ni un traspaso se proponen ni se votan. */
class CU63Y64ApagadosTest extends BaseDeCU63 {

    private static final BigDecimal QUORUM = new BigDecimal("0.600");

    private CU63Acordar apagado;

    @BeforeEach
    void apagar() {
        apagado = con("false");
    }

    private static CU63Acordar con(String valor) {
        return con(new InterruptoresDeGrupos(valor, valor));
    }

    private static CU63Acordar con(InterruptoresDeGrupos interruptores) {
        return new CU63Acordar(
                new Datos(dsl), new AcuerdoRepositorio(), new Outbox("grupos"), Reloj.delSistema(), interruptores);
    }

    private UUID proponerCon(CU63Acordar cu, UUID grupo, String tipo) {
        return transaccion.execute(e -> cu.proponer(
                new CU63Acordar.EntradaPropuesta(
                        grupo,
                        tipo,
                        "propuesta de prueba",
                        proponente,
                        QUORUM,
                        Optional.empty(),
                        OffsetDateTime.now().plusDays(7)),
                contexto()));
    }

    private static void esperarApagado(String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable pedido) {
        assertThatThrownBy(pedido)
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).isEqualTo(codigo))
                .hasMessageContaining("Todavía no está disponible");
    }

    private int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "", "si", "1"})
    @DisplayName("rechaza proponer una disolucion si el interruptor falta o esta mal escrito, y no deja fila")
    void noSePropone(String valor) {
        UUID grupo = fixtura.grupoConformado(3);

        esperarApagado("AP-CU63-07", () -> proponerCon(con(valor), grupo, "DISOLUCION"));

        assertThat(contar("SELECT count(*)::int FROM grupos.acuerdo WHERE grupo_id = ?", grupo))
                .isZero();
    }

    @Test
    @DisplayName("rechaza votar una disolucion que se propuso antes de apagarlo: no queda voto y sigue abierta")
    void noSeVota() {
        UUID grupo = fixtura.grupoConformado(3);
        UUID votante = fixtura.participantesConCupo(grupo, 3).get(0);
        UUID acuerdo = proponer(grupo, "DISOLUCION", QUORUM, Optional.empty());

        esperarApagado(
                "AP-CU63-07", () -> transaccion.execute(e -> apagado.votar(acuerdo, votante, "A_FAVOR", contexto())));

        assertThat(contar("SELECT count(*)::int FROM grupos.voto_participante WHERE acuerdo_id = ?", acuerdo))
                .isZero();
        assertThat(estadoDelAcuerdo(acuerdo)).isEqualTo("ABIERTO");
    }

    @Test
    @DisplayName("rechaza proponer y votar un traspaso apagado, y cada interruptor manda solo sobre lo suyo")
    void elTraspaso() {
        UUID grupo = fixtura.grupoConformado(3);
        UUID votante = fixtura.participantesConCupo(grupo, 3).get(0);
        UUID acuerdo = proponer(grupo, "TRASPASO_CUPO", QUORUM, Optional.empty());

        esperarApagado("AP-CU63-09", () -> proponerCon(apagado, fixtura.grupoConformado(3), "TRASPASO_CUPO"));
        esperarApagado(
                "AP-CU63-09", () -> transaccion.execute(e -> apagado.votar(acuerdo, votante, "A_FAVOR", contexto())));

        var soloTraspaso = con(new InterruptoresDeGrupos("false", "true"));
        assertThat(proponerCon(soloTraspaso, fixtura.grupoConformado(3), "TRASPASO_CUPO"))
                .isNotNull();
        esperarApagado("AP-CU63-07", () -> proponerCon(soloTraspaso, fixtura.grupoConformado(3), "DISOLUCION"));
    }

    @Test
    @DisplayName("reintento de cancelar una votacion abierta, apagado: la cancela una vez y no emite otra")
    void quienPropusoCancela() {
        UUID acuerdo = proponer(fixtura.grupoConformado(3), "DISOLUCION", QUORUM, Optional.empty());
        int antes = eventos(acuerdo);

        for (int vez = 0; vez < 2; vez++) {
            String estado = transaccion.execute(e -> apagado.cancelar(acuerdo, false, contexto()));
            assertThat(estado).isEqualTo("CANCELADO");
        }

        assertThat(estadoDelAcuerdo(acuerdo)).isEqualTo("CANCELADO");
        assertThat(eventos(acuerdo)).isEqualTo(antes + 1);
    }

    @Test
    @DisplayName("rechaza cancelar si no la propuso ni administra, o si ya termino")
    void noSeCancela() {
        UUID disolucion = proponer(fixtura.grupoConformado(3), "DISOLUCION", QUORUM, Optional.empty());
        var otro = ContextoSesion.de(
                fixtura.usuario(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));

        assertThatThrownBy(() -> transaccion.execute(e -> apagado.cancelar(disolucion, false, otro)))
                .hasMessageContaining("no existe");

        transaccionDelDueno.execute(e -> {
            dslFixtura.execute("UPDATE grupos.acuerdo SET estado = 'RECHAZADO' WHERE id = ?", disolucion);
            return null;
        });
        assertThatThrownBy(() -> transaccion.execute(e -> apagado.cancelar(disolucion, false, contexto())))
                .hasMessageContaining("ya terminó");
    }

    private int eventos(UUID agregado) {
        return contar("SELECT count(*)::int FROM grupos.evento_dominio WHERE agregado_id = ?", agregado);
    }
}
