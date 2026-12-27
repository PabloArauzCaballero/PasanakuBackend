package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo;
import bo.aportaya.aportes.aplicacion.CU21AbrirCuotaDelPeriodo.PeriodoAbierto;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo;
import bo.aportaya.aportes.aplicacion.CalendarioDelPeriodo.Cupo;
import bo.aportaya.aportes.infraestructura.PersonasDeAportesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · la cuota guarda de quien es cuando {@code grupos} lo dice al abrir el periodo. PostgreSQL y rol reales. */
class PersonasDeLaCuotaRepositorioTest extends BaseDeCalendario {

    private static final LocalDate LIMITE = LocalDate.of(2026, 6, 12);
    private static final LocalDate GRACIA = LocalDate.of(2026, 6, 15);

    private final PersonasDeAportesRepositorio personas = new PersonasDeAportesRepositorio();

    private void abrir(
            FixturaDeAportes.PeriodoDePrueba p, Function<FixturaDeAportes.CupoDePrueba, Optional<UUID>> quien) {
        List<Cupo> cupos = p.cupos().stream()
                .map(c -> new Cupo(c.cupoId(), c.participanteId(), quien.apply(c), bob("500.00")))
                .toList();
        var periodo = new CalendarioDelPeriodo.Periodo(p.periodoId(), p.grupoId(), 2, "ABIERTO", LIMITE, GRACIA, cupos);
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            return new CU21AbrirCuotaDelPeriodo(
                            new Datos(dsl),
                            consumidos,
                            generador(),
                            mora(Reloj.delSistema()),
                            retirados(Reloj.delSistema()))
                    .procesar(new PeriodoAbierto(UUID.randomUUID(), UUID.randomUUID(), periodo));
        });
    }

    private long enMora() {
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> new Datos(dsl)
                .conContexto(ctx, d -> personas.delDineroEnMora(d, LocalDate.of(2026, 6, 1), GRACIA.plusDays(5), "BOB")
                        .total()));
    }

    private int sinDuena(UUID periodo) {
        return contar(
                "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE periodo_id = ? AND titular_usuario_id IS NULL",
                periodo);
    }

    private FixturaDeAportes.PeriodoDePrueba periodo(int cupos) {
        fixtura.feriado(LocalDate.of(2026, 6, 6), "Dia del Maestro - sintetico de prueba");
        return fixtura.periodoAbierto(cupos, LIMITE, GRACIA);
    }

    @Test
    @DisplayName("correcto: con la persona en el evento, se la cuenta en la mora aunque nunca haya emitido una orden")
    void seLasCuenta() {
        var p = periodo(3);
        long antes = enMora();

        abrir(p, c -> Optional.of(c.usuarioId()));

        assertThat(sinDuena(p.periodoId())).isZero();
        assertThat(enMora() - antes).isEqualTo(3);
    }

    @Test
    @DisplayName("límite: una persona con dos participantes es una; un evento de antes genera la cuota y no la cuenta")
    void unaSolaYSinCampo() {
        var dos = periodo(2);
        UUID persona = dos.cupos().get(0).usuarioId();
        long antes = enMora();
        abrir(dos, c -> Optional.of(persona));
        assertThat(enMora() - antes).isEqualTo(1);

        var viejo = fixtura.periodoAbierto(2, LIMITE, GRACIA);
        abrir(viejo, c -> Optional.empty());
        assertThat(sinDuena(viejo.periodoId())).isEqualTo(2);
        assertThat(enMora() - antes).isEqualTo(1);
    }

    @Test
    @DisplayName("límite: si la cuota ya existía sin su persona, el evento la completa; una vez puesta, no cambia")
    void completaLaQueYaExistia() {
        var p = periodo(2);
        abrir(p, c -> Optional.empty());
        assertThat(sinDuena(p.periodoId())).isEqualTo(2);

        abrir(p, c -> Optional.of(c.usuarioId()));
        abrir(p, c -> Optional.of(UUID.randomUUID()));

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.obligacion_aporte o
                          JOIN grupos.participante pa ON pa.id = o.participante_id AND pa.usuario_id = o.titular_usuario_id
                         WHERE o.periodo_id = ?
                        """,
                        p.periodoId()))
                .isEqualTo(2);
    }
}
