package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.Extracto.Asentado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-15 · La cuenta del extracto, sin base. */
class ExtractoTest {

    private static final LocalDate DESDE = LocalDate.parse("2026-11-01");
    private static final LocalDate HASTA = LocalDate.parse("2026-11-30");

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static Asentado asentado(String tipo, boolean credito, String monto, String glosa) {
        return new Asentado(
                UUID.randomUUID(),
                tipo,
                credito,
                bob(monto),
                glosa,
                false,
                OffsetDateTime.parse("2026-12-01T03:59:59Z"));
    }

    private static String descripcion(String tipo, boolean credito, String glosa) {
        return Extracto.componer(DESDE, HASTA, bob("0"), List.of(asentado(tipo, credito, "1", glosa)))
                .lineas()
                .get(0)
                .descripcion();
    }

    @Test
    @DisplayName("cada renglon lleva el saldo que deja, y los totales explican el final")
    void saldoCorrido() {
        var e = Extracto.componer(
                DESDE,
                HASTA,
                bob("0.10"),
                List.of(
                        asentado("RECARGA", true, "0.20", ""),
                        asentado("RETIRO", false, "0.30", ""),
                        asentado("RECARGA", true, "9.99", "")));

        assertThat(e.lineas()).extracting(Extracto.Linea::saldo).containsExactly(bob("0.30"), bob("0.00"), bob("9.99"));
        assertThat(e.saldoFinal())
                .isEqualTo(e.saldoInicial().mas(e.totalCreditos()).menos(e.totalDebitos()));
    }

    @Test
    @DisplayName("la hora es la de La Paz: las 03:59 UTC del 1 son todavia el 30")
    void horaDeLaPaz() {
        var linea = Extracto.componer(DESDE, HASTA, bob("0"), List.of(asentado("RECARGA", true, "1", "")))
                .lineas()
                .get(0);

        assertThat(linea.cuando().toLocalDate()).isEqualTo(HASTA);
    }

    @Test
    @DisplayName("la descripcion no muestra la glosa interna; solo el concepto de una transferencia")
    void descripciones() {
        assertThat(descripcion("APORTE_A_GRUPO", false, "Aporte del pago 1b9e")).isEqualTo("Cuota de tu pasanaku");
        assertThat(descripcion("TRANSFERENCIA_P2P", true, " almuerzo ")).isEqualTo("Transferencia recibida: almuerzo");
        assertThat(descripcion("TRANSFERENCIA_P2P", false, " ")).isEqualTo("Transferencia enviada");
        assertThat(descripcion("TIPO_NUEVO", false, "x")).isEqualTo("Egreso");
        assertThat(descripcion("TRANSFERENCIA_P2P", false, "\uD83C\uDF89\uD83D\uDE4F"))
                .isEqualTo("Transferencia enviada");
        assertThat(descripcion("TRANSFERENCIA_P2P", false, "\u041e\u0431\u0435\u0434"))
                .as("cirilico: llega a la planilla")
                .isEqualTo("Transferencia enviada: \u041e\u0431\u0435\u0434");
        assertThat(descripcion("TRANSFERENCIA_P2P", true, "\u5348\u9910"))
                .isEqualTo("Transferencia recibida: \u5348\u9910");
    }

    @Test
    @DisplayName("todos los tipos que admite la base tienen su nombre")
    void ningunTipoSinNombre() throws java.io.IOException {
        var raiz = java.nio.file.Path.of("").toAbsolutePath().getParent().getParent();
        String ddl = java.nio.file.Files.readString(
                raiz.resolve("sql/10_tablas/10_billetera_custodia/transaccion_billetera.sql"));
        String lista = ddl.substring(ddl.indexOf("CHECK (tipo IN (") + 16);
        for (String tipo :
                lista.substring(0, lista.indexOf(")")).replace("'", "").split(", ")) {
            assertThat(descripcion(tipo, true, "")).as(tipo).isNotEqualTo("Ingreso");
        }
    }
}
