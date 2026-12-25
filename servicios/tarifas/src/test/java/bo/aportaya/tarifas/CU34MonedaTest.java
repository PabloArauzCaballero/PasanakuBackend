package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.SalidaPublicacion;
import bo.aportaya.tarifas.aplicacion.ConsultarTarifarios;
import bo.aportaya.tarifas.aplicacion.MonedaQueNoCoincide;
import bo.aportaya.tarifas.infraestructura.HistorialDeTarifariosRepositorio;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-34 · la moneda del delta de ingreso estimado (EJEC-7b, B-10, regla 91.1.2), contra la base real.
 *
 * <p>{@code simulacion_tarifa} no tiene moneda: el delta esta en la {@code moneda_base} del tarifario, que la version
 * nueva hereda del base. La entrada puede traer {@code moneda} (opcional); si contradice la del tarifario base, se
 * rechaza sin publicar nada. Corre en BOB y en USD para que una moneda fija en el codigo falle.
 *
 * <p>{@code catalogo.tarifario} no se limpia entre pruebas: cada una usa su propio codigo.
 */
class CU34MonedaTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Base(String codigo, UUID tarifarioId, ContextoSesion ctx) {}

    private Base vigenteEn(String monedaBase) {
        String codigo = "TAR-" + UUID.randomUUID().toString().substring(0, 8);
        UUID tarifario = fixtura.tarifarioVigente(codigo, monedaBase);
        fixtura.activar(tarifario);
        return new Base(codigo, tarifario, contextoDe(fixtura.usuario()));
    }

    private static EntradaPublicacion publicacion(Base b, String moneda) {
        return new EntradaPublicacion(
                b.tarifarioId(),
                "Version nueva",
                "INCREMENTO",
                30,
                b.ctx().usuarioId(),
                "ACTA-2026-07",
                "https://aportaya.test/tarifario/v2",
                "b".repeat(64),
                "CORREO",
                false,
                "{}",
                "{}",
                new BigDecimal("1200.00"),
                340,
                moneda);
    }

    private static ConsultarTarifarios.Tarifario versionNueva(Base b) {
        var consultas = new ConsultarTarifarios(new Datos(dsl), new HistorialDeTarifariosRepositorio());
        var ctx = ContextoSesion.de(
                b.ctx().usuarioId(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        var pagina = transaccion.execute(t -> consultas.listar(
                Optional.of(b.codigo()), List.of("EN_PREAVISO"), Optional.empty(), Optional.empty(), 25, ctx));
        assertThat(pagina.items()).hasSize(1);
        return pagina.items().get(0);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"BOB", "USD"})
    @DisplayName(
            "Dado un tarifario base en una moneda · Cuando se publica la versión siguiente sin indicar moneda · Entonces se publica y la simulación queda en la moneda del tarifario base")
    void sinMonedaRigeLaDelTarifarioBase(String monedaBase) {
        Base b = vigenteEn(monedaBase);

        SalidaPublicacion salida = transaccion.execute(t -> tarifarioCU.publicar(publicacion(b, null), b.ctx()));

        assertThat(salida.estado()).isEqualTo("EN_PREAVISO");
        var nueva = versionNueva(b);
        assertThat(nueva.monedaBase()).isEqualTo(monedaBase);
        assertThat(nueva.simulacion()).hasValueSatisfying(s -> {
            assertThat(s.deltaIngresoEstimado()).isEqualByComparingTo("1200.00");
            assertThat(s.moneda()).isEqualTo(monedaBase);
        });
    }

    @Test
    @DisplayName(
            "Dado un tarifario base en USD · Cuando se publica la versión siguiente con el delta en USD · Entonces se publica con el delta en USD")
    void conLaMonedaDelTarifarioBase() {
        Base b = vigenteEn("USD");

        SalidaPublicacion salida = transaccion.execute(t -> tarifarioCU.publicar(publicacion(b, "USD"), b.ctx()));

        assertThat(salida.estado()).isEqualTo("EN_PREAVISO");
        assertThat(versionNueva(b).simulacion())
                .hasValueSatisfying(s -> assertThat(s.moneda()).isEqualTo("USD"));
    }

    @Test
    @DisplayName(
            "Dado un tarifario base en USD · Cuando se publica la versión siguiente con el delta en BOB · Entonces se rechaza la moneda y no se publica nada")
    void conOtraMonedaSeRechaza() {
        Base b = vigenteEn("USD");

        assertThatThrownBy(() -> transaccion.execute(t -> tarifarioCU.publicar(publicacion(b, "BOB"), b.ctx())))
                .isInstanceOfSatisfying(
                        MonedaQueNoCoincide.class, e -> assertThat(e.campo()).isEqualTo("moneda"))
                .hasMessageContaining("USD");

        // Solo queda el tarifario base: ni version nueva, ni cambio, ni simulacion.
        assertThat(contar("SELECT count(*)::int FROM catalogo.tarifario WHERE codigo = ?", b.codigo()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.cambio_tarifario WHERE tarifario_anterior_id = ?",
                        b.tarifarioId()))
                .isZero();
    }
}
