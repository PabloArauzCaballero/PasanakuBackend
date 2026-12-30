package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21AbrirPrimeraCuota;
import bo.aportaya.aportes.aplicacion.CU21AbrirPrimeraCuota.GrupoIniciado;
import bo.aportaya.aportes.aplicacion.RegistroDelCalendario;
import bo.aportaya.aportes.infraestructura.CalendarioDeObligacionesRepositorio;
import bo.aportaya.aportes.infraestructura.FeriadosRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.trabajos.RecargosDeMoraDiarios;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * R-GRP-24 · el recargo por mora respeta el tope que fijo cada grupo, en su moneda; sin tope propio, el de la politica
 * general leido en la moneda del grupo. Del inicio del grupo al recargo diario, sobre PostgreSQL y con el rol del servicio.
 */
class CU21TopeDelGrupoTest extends BaseDeCalendario {

    private static final LocalDate LIMITE = LocalDate.of(2026, 5, 12);
    private static final LocalDate GRACIA = LocalDate.of(2026, 5, 15);

    private CU21AbrirPrimeraCuota abridor() {
        Datos datos = new Datos(dsl);
        return new CU21AbrirPrimeraCuota(
                datos,
                consumidos,
                new RegistroDelCalendario(
                        datos,
                        new FeriadosRepositorio(),
                        new CalendarioDeObligacionesRepositorio(),
                        new ObligacionRepositorio(),
                        new Outbox("aportes"),
                        new bo.aportaya.aportes.infraestructura.AuditoriaRepositorio(),
                        bo.aportaya.plataforma.dominio.Reloj.delSistema()),
                new java.math.BigDecimal("100.00"));
    }

    private GrupoIniciado inicio(FixturaDeAportes.PeriodoDePrueba p, String cuota, Moneda moneda, String tope) {
        return new GrupoIniciado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                p.grupoId(),
                p.periodoId(),
                1,
                LIMITE,
                GRACIA,
                p.cupos().stream()
                        .map(c -> new CU21AbrirPrimeraCuota.Cupo(
                                c.cupoId(), c.participanteId(), Dinero.de(cuota, moneda)))
                        .toList(),
                Optional.ofNullable(tope).map(t -> Dinero.de(t, moneda)));
    }

    /** Un grupo de un cupo ya iniciado, con la cuota 1 vencida. */
    private FixturaDeAportes.PeriodoDePrueba grupo(String cuota, Moneda moneda, String tope) {
        fixtura.feriado(LocalDate.of(2026, 5, 1), "Dia del Trabajo - feriado nacional");
        var p = fixtura.periodoAbierto(1, LIMITE, GRACIA);
        dslFixtura.execute("UPDATE grupos.grupo SET moneda = ? WHERE id = ?", moneda.name(), p.grupoId());
        transaccion.execute(t -> abridor().procesar(inicio(p, cuota, moneda, tope)));
        return p;
    }

    private void correrElRecargo() {
        transaccion.executeWithoutResult(t -> new RecargosDeMoraDiarios(cobroCU).correr());
    }

    private String recargoDe(FixturaDeAportes.PeriodoDePrueba p) {
        var filas = dslFixtura.fetch(
                "SELECT moneda, monto_esperado FROM aportes.obligacion_aporte WHERE tipo = 'RECARGO_MORA' AND grupo_id = ?",
                p.grupoId());
        assertThat(filas).hasSize(1);
        return filas.get(0).get("moneda", String.class).trim() + " "
                + filas.get(0).get("monto_esperado", BigDecimal.class).toPlainString();
    }

    private void general(String tipo, String valor) {
        fixtura.politicaDeMora(null, 3, tipo, valor, "100.00");
    }

    @Test
    @DisplayName(
            "Dados dos grupos con topes distintos y la misma cuota vencida · Cuando corre el recargo diario · Entonces cada uno paga hasta su propio tope, a la tasa de siempre")
    void dosTopes() {
        general("PORCENTUAL", "2.00");
        var bajo = grupo("1000.00", Moneda.BOB, "5.00");
        var alto = grupo("1000.00", Moneda.BOB, "100.00");

        correrElRecargo();

        assertThat(recargoDe(bajo)).isEqualTo("BOB 5.00");
        assertThat(recargoDe(alto)).isEqualTo("BOB 20.00");
    }

    @Test
    @DisplayName(
            "Dado un grupo en dolares con la cuota vencida · Cuando corre el recargo diario · Entonces paga hasta su tope en dolares, o hasta el general leido en dolares")
    void enDolares() {
        general("PORCENTUAL", "2.00");
        var propio = grupo("5000.00", Moneda.USD, "30.00");
        var sinTope = grupo("8000.00", Moneda.USD, null);

        correrElRecargo();

        assertThat(recargoDe(propio)).isEqualTo("USD 30.00");
        assertThat(recargoDe(sinTope)).isEqualTo("USD 100.00");
    }

    @Test
    @DisplayName(
            "Dado un grupo que no fijo su tope · Cuando se inicia y corre el recargo diario · Entonces rige la politica general y no nace una politica del grupo")
    void sinTopePropio() {
        general("PORCENTUAL", "2.00");
        var p = grupo("8000.00", Moneda.BOB, null);

        correrElRecargo();

        assertThat(recargoDe(p)).isEqualTo("BOB 100.00");
        assertThat(contar("SELECT count(*)::int FROM aportes.politica_mora WHERE grupo_id = ?", p.grupoId()))
                .isZero();
    }

    @Test
    @DisplayName("cuadre: con la cuota menor que el tope, el recargo no pasa de la cuota (R-GRP-22)")
    void laCuotaManda() {
        general("FIJO", "60.00");
        var p = grupo("40.00", Moneda.BOB, "80.00");

        correrElRecargo();

        assertThat(recargoDe(p)).isEqualTo("BOB 40.00");
    }

    @Test
    @DisplayName(
            "reintento: la politica del grupo toma dias y tasa de la general, la cuota apunta a ella y repetir el inicio no la cambia")
    void unaSolaPolitica() {
        general("PORCENTUAL", "2.00");
        var p = grupo("1000.00", Moneda.BOB, "5.00");
        transaccion.execute(t -> abridor().procesar(inicio(p, "1000.00", Moneda.BOB, "90.00")));

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.politica_mora m
                          JOIN aportes.obligacion_aporte o ON o.politica_mora_id = m.id
                         WHERE m.grupo_id = ? AND m.tope_recargo = 5.00 AND m.valor_recargo = 2.00 AND m.dias_gracia = 3
                        """,
                        p.grupoId()))
                .isEqualTo(1);
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE aportes.politica_mora SET tope_recargo = 90 WHERE grupo_id = ?", p.grupoId()))
                .hasMessageContaining("R-GRP-24");
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("rechaza: un inicio con el tope en 100,01 o en cero no abre cuotas ni queda consumido")
    @ValueSource(strings = {"100.01", "0.00"})
    void topeInvalido(String tope) {
        general("PORCENTUAL", "2.00");

        assertThatThrownBy(() -> grupo("1000.00", Moneda.BOB, tope)).isInstanceOf(IllegalArgumentException.class);

        assertThat(contar("SELECT count(*)::int FROM aportes.obligacion_aporte"))
                .isZero();
        assertThat(contar("SELECT count(*)::int FROM aportes.evento_consumido")).isZero();
    }

    @Test
    @DisplayName(
            "rechaza: la base sostiene el maximo sola, una politica con tope 100,01 no entra, sea de un grupo o la general")
    void laBaseLoSostiene() {
        assertThatThrownBy(() -> fixtura.politicaDeMora(null, 3, "PORCENTUAL", "2.00", "100.01"))
                .hasMessageContaining("ck_politica_mora_tope_maximo");
    }

    @Test
    @DisplayName("rechaza: sin politica general no se pierde en silencio el tope que fijo el grupo")
    void sinPoliticaGeneral() {
        assertThatThrownBy(() -> grupo("1000.00", Moneda.BOB, "5.00")).isInstanceOf(IllegalStateException.class);
    }
}
