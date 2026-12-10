package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.EvaluarSolvenciaDelFondo;
import bo.aportaya.garantia.aplicacion.SolvenciaPeriodicaDeLosFondos;
import bo.aportaya.garantia.dominio.puertos.SaldoDelFondoEnElMayor;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.S3.M7 · la solvencia vigilada en serie y la alerta que sale por el outbox, contra PostgreSQL real. El mayor es un
 * DOBLE declarado (regla 65) que responde por grupo; el umbral (500.00 BOB) es SINTETICO.
 */
class CUSolvenciaPeriodicaTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Fondo(UUID grupo, UUID fondo) {}

    private Fondo fondo() {
        var e = fixtura.escenario(fixtura.usuario());
        UUID politica = fixtura.politica(e.grupoId(), "100.00", "50000.00", "50000.00", 3, "100000.00", 15);
        return new Fondo(e.grupoId(), fixtura.fondo(e.grupoId(), politica, "10.00"));
    }

    private SolvenciaPeriodicaDeLosFondos servicio(
            Map<UUID, Optional<String>> saldos, java.util.Set<UUID> queExplotan) {
        SaldoDelFondoEnElMayor mayor = (g, m) -> {
            if (queExplotan.contains(g)) {
                throw new IllegalStateException("mayor caido");
            }
            return saldos.getOrDefault(g, Optional.empty()).map(s -> Dinero.de(s, m));
        };
        var evaluar = new EvaluarSolvenciaDelFondo(mayor, ParametrosSinteticos.parametros());
        return new SolvenciaPeriodicaDeLosFondos(
                new Datos(dsl),
                transaccion,
                new FondoRepositorio(),
                evaluar,
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    private int avisos(Fondo f) {
        return contar(
                "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_en_alerta' AND agregado_id = ?",
                f.fondo());
    }

    @Test
    @DisplayName(
            "correcto · el fondo bajo el umbral (499.99) publica un aviso con el faltante 0.01; el solvente (800.00) no publica nada")
    void correcto() {
        var bajo = fondo();
        var sano = fondo();
        var s = servicio(
                Map.of(bajo.grupo(), Optional.of("499.99"), sano.grupo(), Optional.of("800.00")), java.util.Set.of());

        var vuelta = s.evaluarTodos(UUID.randomUUID());

        assertThat(vuelta.enAlerta()).isGreaterThanOrEqualTo(1);
        assertThat(avisos(bajo)).isEqualTo(1);
        assertThat(avisos(sano)).isZero();
        String payload = (String) dsl.fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = 'garantia.fondo_en_alerta' AND agregado_id = ?",
                        bajo.fondo())
                .get(0);
        assertThat(payload).contains("0.01", "500.00", "BOB");
    }

    @Test
    @DisplayName(
            "limite · saldo igual al umbral no alerta; cero alerta; la segunda vuelta del mismo dia no repite el aviso; un fondo cerrado no se vigila")
    void limite() {
        var igual = fondo();
        var cero = fondo();
        var cerrado = fondo();
        dsl.execute("UPDATE garantia.fondo_garantia SET estado = 'CERRADO' WHERE id = ?", cerrado.fondo());
        var s = servicio(
                Map.of(
                        igual.grupo(),
                        Optional.of("500.00"),
                        cero.grupo(),
                        Optional.of("0.00"),
                        cerrado.grupo(),
                        Optional.of("1.00")),
                java.util.Set.of());

        s.evaluarTodos(UUID.randomUUID());
        s.evaluarTodos(UUID.randomUUID());

        assertThat(avisos(igual)).isZero();
        assertThat(avisos(cero)).isEqualTo(1);
        assertThat(avisos(cerrado)).isZero();
    }

    @Test
    @DisplayName(
            "invalido · mayor que no responde = no verificable (nunca solvente ni alerta); mayor que explota en un fondo no frena a los demas")
    void invalido() {
        var mudo = fondo();
        var roto = fondo();
        var bajo = fondo();
        var s = servicio(Map.of(bajo.grupo(), Optional.of("1.00")), java.util.Set.of(roto.grupo()));

        var vuelta = s.evaluarTodos(UUID.randomUUID());

        assertThat(vuelta.noVerificables()).isGreaterThanOrEqualTo(1);
        assertThat(vuelta.fallidos()).isGreaterThanOrEqualTo(1);
        assertThat(avisos(mudo)).isZero();
        assertThat(avisos(roto)).isZero();
        assertThat(avisos(bajo)).isEqualTo(1);
    }
}
