package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.ConsultarComprasTrabadas;
import bo.aportaya.publicidad.aplicacion.EsperaDeReintentos;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.dominio.CompraTrabada;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-139 · la lista de compras trabadas: las mismas que cuenta la alarma. PostgreSQL real con el rol del servicio. */
class CU139ComprasTrabadasTest extends BaseDeCompras {

    private ConsultarComprasTrabadas trabadas;

    @BeforeEach
    void preparar() {
        trabadas = new ConsultarComprasTrabadas(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new EsperaDeReintentos(
                        Duration.ofMinutes(1),
                        Duration.ofMinutes(30),
                        3,
                        Duration.ofMinutes(10),
                        Duration.ofMinutes(2)),
                () -> Instant.now().plus(adelanto));
    }

    /** Todas las paginas, de a dos: la base la comparten otras pruebas. */
    private List<CompraTrabada> todas() {
        var filas = new ArrayList<CompraTrabada>();
        String cursor = null;
        do {
            var p = trabadas.listar(2, cursor, contextoDe(UUID.randomUUID()));
            filas.addAll(p.items());
            cursor = p.proximoCursor().orElse(null);
        } while (cursor != null);
        return filas;
    }

    private Vista sinPagar(Resultado resultado, String codigo) {
        nucleo.alPagar = resultado;
        nucleo.codigoAlPagar = codigo;
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        assertThatThrownBy(() -> confirmar(compra, UUID.randomUUID().toString(), representante))
                .isInstanceOf(RuntimeException.class);
        return compra;
    }

    @Test
    @DisplayName(
            "compensa: una entrega sin pagar aparece a los 10 minutos con el negocio, el paso y el código de núcleo, y se va al pagarse")
    void aparecenYSeVan() {
        Vista compra = sinPagar(Resultado.NO_DISPONIBLE, "AP-CU13-11");
        adelanto = Duration.ofMinutes(9);
        cu139.retomar(500);
        assertThat(todas()).noneMatch(t -> t.compraId().equals(compra.compraId()));

        adelanto = Duration.ofMinutes(11);
        assertThat(todas())
                .filteredOn(t -> t.compraId().equals(compra.compraId()))
                .singleElement()
                .satisfies(t -> {
                    assertThat(t.socioId()).isEqualTo(socio);
                    assertThat(t.negocio()).isNotBlank();
                    assertThat(t.paso()).isEqualTo("PAGAR_AL_NEGOCIO");
                    assertThat(t.intentos()).isEqualTo(1);
                    assertThat(t.ultimoError()).contains("AP-CU13-11");
                    assertThat(t.seReintentaSola()).isTrue();
                    assertThat(t.proximoIntentoEn()).isPresent();
                });

        nucleo.alPagar = Resultado.HECHO;
        cu139.retomar(500);
        assertThat(todas()).noneMatch(t -> t.compraId().equals(compra.compraId()));
    }

    @Test
    @DisplayName(
            "rechaza prometer un reintento de lo que núcleo negó por una regla: aparece en el momento y con su código")
    void rechazada() {
        Vista compra = sinPagar(Resultado.RECHAZADA, "AP-CU13-05");
        assertThat(todas())
                .filteredOn(t -> t.compraId().equals(compra.compraId()))
                .singleElement()
                .satisfies(t -> {
                    assertThat(t.seReintentaSola()).isFalse();
                    assertThat(t.proximoIntentoEn()).isEmpty();
                    assertThat(t.ultimoError()).contains("AP-CU13-05");
                });
    }

    @Test
    @DisplayName("compensa: una cancelación sin devolver aparece como tal, y la lista y la alarma cuentan lo mismo")
    void listaYAlarmaCoinciden() {
        Vista compra = comprar(UUID.randomUUID().toString(), oferta, "120.00");
        nucleo.alLiberar = Resultado.NO_DISPONIBLE;
        assertThatThrownBy(() ->
                        cu139.cancelar(compra.compraId(), UUID.randomUUID().toString(), contextoDe(comprador)))
                .isInstanceOf(RuntimeException.class);
        sinPagar(Resultado.NO_DISPONIBLE, "HTTP_503");
        sinPagar(Resultado.RECHAZADA, "AP-CU13-05");
        adelanto = Duration.ofMinutes(11);

        var filas = todas();
        assertThat(filas).hasSize(cu139.trabadas()).doesNotHaveDuplicates();
        assertThat(filas)
                .isSortedAccordingTo(Comparator.comparing(CompraTrabada::desde)
                        .thenComparing(t -> t.compraId().toString()));
        assertThat(filas)
                .filteredOn(t -> t.compraId().equals(compra.compraId()))
                .singleElement()
                .extracting(CompraTrabada::paso)
                .isEqualTo("DEVOLVER_AL_CLIENTE");
    }

    @Test
    @DisplayName("compensa: una compra cerrada con su saldo sin devolver aparece con ese paso, y se va al devolverse")
    void cerradaConSaldo() {
        String clave = UUID.randomUUID().toString();
        nucleo.retenerSinContestar = true;
        assertThatThrownBy(() -> comprar(clave, oferta, "120.00")).isInstanceOf(RuntimeException.class);
        adelanto = Duration.ofMinutes(3);
        cu139.retomar(500);
        UUID compra = idPorClave(clave);
        nucleo.apartaTarde(compra);
        nucleo.alLiberar = Resultado.NO_DISPONIBLE;
        adelanto = Duration.ofMinutes(70);
        cu139.retomar(500);
        assertThat(todas()).noneMatch(t -> t.compraId().equals(compra));

        adelanto = Duration.ofMinutes(81);
        assertThat(todas())
                .filteredOn(t -> t.compraId().equals(compra))
                .singleElement()
                .satisfies(t -> {
                    assertThat(t.paso()).isEqualTo("DEVOLVER_AL_CLIENTE");
                    assertThat(t.seReintentaSola()).isTrue();
                });

        nucleo.alLiberar = Resultado.HECHO;
        cu139.retomar(500);
        assertThat(todas()).noneMatch(t -> t.compraId().equals(compra));
    }
}
