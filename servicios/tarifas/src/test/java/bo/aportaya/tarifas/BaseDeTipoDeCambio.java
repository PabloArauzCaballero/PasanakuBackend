package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CargarTipoDeCambioOficial;
import bo.aportaya.tarifas.aplicacion.RegistroDeTipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.dominio.puertos.PaginaOficialDelBcb;
import bo.aportaya.tarifas.dominio.puertos.PaginaOficialDelBcb.Descarga;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * Armado comun de las pruebas del tipo de cambio oficial con la base REAL (D29): la descarga de la portada del BCB con un
 * doble declarado (HTML grabado), la carga con el guardado real y un tarifario en bolivianos.
 */
abstract class BaseDeTipoDeCambio extends BaseDeTarifas {

    protected static final String URL = "https://bcb.test/portada";
    protected static final TipoDeCambioRepositorio REPO = new TipoDeCambioRepositorio();

    protected final LocalDate hoy = Reloj.delSistema().hoy();

    @BeforeEach
    @AfterEach
    void limpiarCotizaciones() {
        dslFixtura.execute(
                "DELETE FROM catalogo.tipo_cambio WHERE moneda_origen = 'USD' AND moneda_destino = 'BOB'"
                        + " AND fecha >= ?",
                hoy.minusDays(30));
        fixtura.limpiar();
    }

    protected static String portada(LocalDate fecha, String valor) {
        try (var in = CU30TipoDeCambioTest.class.getResourceAsStream("/bcb/portada-recorte-20261209.html")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("datetime=\"2026-12-08\"", "datetime=\"" + fecha + "\"")
                    .replace(">12,10<", ">" + valor + "<");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** La carga con el guardado REAL, en su transaccion (en produccion la abre el proxy de @Transactional). */
    protected CargarTipoDeCambioOficial carga(String html, Reloj reloj) {
        var registro = new RegistroDeTipoDeCambioOficial(new Datos(dsl), REPO, reloj) {
            @Override
            public Guardado registrar(TipoDeCambioOficial cotizacion, String url, Traza traza) {
                return transaccion.execute(t -> super.registrar(cotizacion, url, traza));
            }
        };
        PaginaOficialDelBcb pagina = () -> new Descarga(URL, html);
        return new CargarTipoDeCambioOficial(pagina, registro, reloj, 5);
    }

    protected CargarTipoDeCambioOficial cargaDeHoy(String valor) {
        return carga(portada(hoy, valor), Reloj.delSistema());
    }

    protected static Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }

    protected int filas() {
        return contar(
                "SELECT count(*) FROM catalogo.tipo_cambio WHERE moneda_origen='USD' AND moneda_destino='BOB'"
                        + " AND fecha >= ?",
                hoy.minusDays(30));
    }

    protected record Escenario(String codigo, String hecho) {}

    /** 0,3% con piso 1 y techo 50, en un tarifario cuya moneda base es BOB. */
    protected Escenario escenarioEnBob() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        String codigo = "TAR-" + sufijo;
        String hecho = "ENTREGA-" + sufijo;
        UUID tarifario = fixtura.tarifarioVigente(codigo, "BOB");
        UUID hechoId = fixtura.hechoGenerador(hecho);
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + sufijo, "0.01", "BANCARIO");
        fixtura.conceptoPorcentual(
                tarifario,
                hechoId,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                "1.00",
                "50.00",
                false,
                false,
                "BENEFICIARIO_DEL_TURNO");
        fixtura.activar(tarifario);
        return new Escenario(codigo, hecho);
    }

    protected bo.aportaya.tarifas.aplicacion.CU30CotizarComision.SalidaCotizacion cotizarEnDolares(
            Escenario e, String dolares) {
        return transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        "clave-" + UUID.randomUUID(),
                        e.codigo(),
                        e.hecho(),
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        Dinero.de(dolares, Moneda.USD),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()),
                contextoDe(fixtura.usuario())));
    }

    protected void rechazaConversion(Escenario e, String motivo) {
        assertThatThrownBy(() -> cotizarEnDolares(e, "100.00"))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(x -> {
                    assertThat(((ErrorDeNegocio) x).codigo().valor()).isEqualTo("AP-CU30-05");
                    assertThat(x.getMessage()).contains(motivo);
                });
    }
}
