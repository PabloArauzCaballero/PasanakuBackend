package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.CalculoDeComision;
import bo.aportaya.tarifas.dominio.PoliticaDeRedondeo;
import bo.aportaya.tarifas.infraestructura.TarifarioRepositorio;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Con la semilla cargada el IVA va por dentro (provisorio); volver a «por fuera» es una correccion versionada. */
class CU30ImpuestosDeLaSemillaTest extends BaseDeTarifas {

    private final LocalDate hoy = LocalDate.now(Reloj.ZONA);
    private final LocalDate manana = hoy.plusDays(1);

    @BeforeEach
    void sembrar() {
        fixtura.limpiar();
        ejecutar(
                Map.of("search_path", "catalogo, nucleo_financiero, public"), leer("sql/60_semillas/05-impuestos.sql"));
        // El guion mira todos los cobros sin facturar: los que dejan otras pruebas se apartan (son de la duena,
        // append-only).
        dslFixtura.execute("ALTER TABLE tarifas.devengo_comision DISABLE TRIGGER USER");
        dslFixtura.execute("UPDATE tarifas.devengo_comision SET estado = 'REVERSADO' WHERE estado <> 'REVERSADO'");
        dslFixtura.execute("ALTER TABLE tarifas.devengo_comision ENABLE TRIGGER USER");
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName("cuadre: con la semilla el IVA va por dentro: 10,50 lleva IVA 1,37 e IT 0,27 y la persona paga 10,50")
    void comoHoy() {
        espera(hoy, "10.50", true, "1.37", "0.27", "10.50");
        espera(hoy, "10.00", false, "1.54", "0.30", "11.84");
    }

    @Test
    @DisplayName(
            "cuadre: con el mismo guion se pasa a «por fuera» desde manana y hoy no cambia; repetirlo no hace nada")
    void desdeManana() {
        corregir("0.13", "si", manana);
        corregir("0.13", "si", manana);

        assertThat(contar("SELECT count(*)::int FROM catalogo.impuesto WHERE codigo = 'IVA'"))
                .isEqualTo(2);
        espera(hoy, "10.50", true, "1.37", "0.27", "10.50");
        espera(manana, "10.50", true, "1.18", "0.27", "10.50");
        espera(manana, "10.00", false, "1.30", "0.30", "11.60");
    }

    @Test
    @DisplayName("cuadre: para volver a IVA 1,21 e IT 0,31 va por_tipo=no; con «si» daria 1,18")
    void volverALaCuentaDeAntes() {
        corregir("0.13", "no", manana);

        espera(manana, "10.50", true, "1.21", "0.31", "10.50");
    }

    @Test
    @DisplayName("rechaza un cambio para hoy y otro distinto para una fecha ya cargada")
    void rechazos() {
        assertThatThrownBy(() -> corregir("0.13", "si", hoy)).hasStackTraceContaining("desde manana");
        corregir("0.13", "si", manana);
        assertThatThrownBy(() -> corregir("0.14", "si", manana)).hasStackTraceContaining("Ya hay una version");
        assertThat(contar("SELECT count(*)::int FROM catalogo.impuesto WHERE codigo = 'IVA'"))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza cambiar el metodo con cobros sin facturar; solo la alicuota si, y ya facturados tambien")
    void cobrosSinFacturar() {
        var facturacion = new FixturaDeFacturacion(dslFixtura);
        String unico = java.util.UUID.randomUUID().toString().substring(0, 8);
        var tarifario = fixtura.tarifarioVigente("TAR-" + unico);
        var concepto = fixtura.conceptoPorcentual(
                tarifario,
                fixtura.hechoGenerador("HECHO-" + unico),
                fixtura.politicaDeRedondeo("CENT-" + unico, "0.01", "BANCARIO"),
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                true,
                true);
        var usuario = fixtura.usuario();
        var devengo = facturacion.devengoCobrado(concepto, tarifario, usuario, "10.50", "2026-12");

        // La lista dice cual es el cobro y que falta para destrabarlo.
        assertThatThrownBy(() -> corregir("0.13", "si", manana))
                .hasStackTraceContaining("sin facturar")
                .hasStackTraceContaining("cobro " + devengo)
                .hasStackTraceContaining("faltan los datos de facturacion");
        assertThat(contar("SELECT count(*)::int FROM catalogo.impuesto WHERE codigo = 'IVA'"))
                .isEqualTo(1);

        var datos = facturacion.datosDeFacturacion(usuario);
        assertThatThrownBy(() -> corregir("0.13", "si", manana)).hasStackTraceContaining("se emite la factura");

        facturacion.factura(devengo, usuario, datos, "10.50", "VALIDADA", null);
        corregir("0.13", "si", manana);
        assertThat(contar("SELECT count(*)::int FROM catalogo.impuesto WHERE codigo = 'IVA'"))
                .isEqualTo(2);
    }

    private void corregir(String alicuota, String porTipo, LocalDate desde) {
        ejecutar(
                Map.of(
                        "cambio.codigo",
                        "IVA",
                        "cambio.alicuota",
                        alicuota,
                        "cambio.tipo_calculo",
                        "SOBRE_PRECIO",
                        "cambio.por_tipo",
                        porTipo,
                        "cambio.base_legal",
                        "sintetica",
                        "cambio.desde",
                        desde.toString()),
                leer("docs/operacion/cambiar-un-impuesto.sql"));
    }

    private void espera(LocalDate dia, String comision, boolean incluye, String iva, String it, String total) {
        var concepto = new CalculoDeComision.Concepto(
                "COM", "Comision", "FIJO", null, new BigDecimal(comision), null, null, true, true, incluye);
        var impuestos = transaccion.execute(t -> new TarifarioRepositorio().impuestosVigentes(dsl, dia));
        var r = CalculoDeComision.calcular(
                Dinero.de(comision, Moneda.BOB), concepto, impuestos, PoliticaDeRedondeo.alCentavo());

        var lineas = r.desglose();
        assertThat(lineas.stream()
                        .filter(l -> l.concepto().equals("IVA"))
                        .findFirst()
                        .orElseThrow()
                        .monto())
                .isEqualTo(Dinero.de(iva, Moneda.BOB));
        assertThat(lineas.stream()
                        .filter(l -> l.concepto().equals("IT"))
                        .findFirst()
                        .orElseThrow()
                        .monto())
                .isEqualTo(Dinero.de(it, Moneda.BOB));
        assertThat(r.montoTotal()).isEqualTo(Dinero.de(total, Moneda.BOB));
    }

    /** En una sola conexion: los ajustes de sesion y despues el archivo tal como esta en el repositorio. */
    private static void ejecutar(Map<String, String> ajustes, String archivo) {
        dslFixtura.connection(conexion -> {
            try (PreparedStatement fijar = conexion.prepareStatement("SELECT set_config(?, ?, false)");
                    Statement sentencia = conexion.createStatement()) {
                for (var ajuste : ajustes.entrySet()) {
                    fijar.setString(1, ajuste.getKey());
                    fijar.setString(2, ajuste.getValue());
                    fijar.execute();
                }
                try {
                    sentencia.execute(archivo);
                } finally {
                    sentencia.execute("RESET search_path");
                }
            }
        });
    }

    private static String leer(String ruta) {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.exists(p.resolve(ruta))) {
            p = p.getParent();
        }
        try {
            return Files.readString(p.resolve(ruta));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
