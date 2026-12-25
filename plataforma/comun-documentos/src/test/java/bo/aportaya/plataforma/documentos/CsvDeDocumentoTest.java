package bo.aportaya.plataforma.documentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Dato;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CsvDeDocumentoTest {

    private static final Documento EXTRACTO = new Documento(
            "Extracto de prueba",
            List.of(new Dato("Cuenta", "****1234"), new Dato("Período", "2026-11")),
            List.of(new Columna("Detalle", Tipo.TEXTO), new Columna("Importe", Tipo.NUMERO)),
            List.of(new Dato("Total BOB", "-10.50")));

    private final CsvDeDocumento csv = CsvDeDocumento.paraSistemas();

    private String escribir(List<List<String>> filas) {
        var salida = new ByteArrayOutputStream();
        csv.escribir(EXTRACTO, filas::forEach, salida);
        return salida.toString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("correcto: datos arriba, encabezado, filas y totales; el importe negativo sale como número")
    void completo() {
        assertThat(escribir(List.of(List.of("Recarga, por QR", "100.00"), List.of("Dijo \"hola\"", "-110.50"))))
                .isEqualTo("\uFEFFExtracto de prueba\r\nCuenta,****1234\r\nPeríodo,2026-11\r\n\r\nDetalle,Importe\r\n"
                        + "\"Recarga, por QR\",100.00\r\n\"Dijo \"\"hola\"\"\",-110.50\r\n\r\nTotal BOB,-10.50\r\n");
    }

    @Test
    @DisplayName("límite: sin filas sale el encabezado y los totales; un importe vacío queda vacío")
    void vacio() {
        assertThat(escribir(List.of())).contains("Detalle,Importe\r\n\r\nTotal BOB");
        assertThat(escribir(List.of(List.of("Sin importe", "")))).contains("Sin importe,\r\n");
    }

    @Test
    @DisplayName("el resumen trae filas, bytes y la huella de lo que se escribió de verdad")
    void resumen() throws Exception {
        var salida = new ByteArrayOutputStream();

        var r = csv.escribir(EXTRACTO, f -> f.accept(List.of("Recarga ñ", "1.00")), salida);

        assertThat(r.filas()).isEqualTo(1);
        assertThat(r.bytes()).isEqualTo(salida.size());
        assertThat(r.huella())
                .isEqualTo(HexFormat.of()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(salida.toByteArray())));
    }

    @Test
    @DisplayName("límite: con muchas filas va escribiendo mientras llegan, sin juntarlas, y no cierra la salida")
    void noJuntaLasFilas() {
        var salida = new ByteArrayOutputStream();
        var cerrada = new AtomicBoolean();
        var espia = new OutputStream() {
            @Override
            public void write(int b) {
                salida.write(b);
            }

            @Override
            public void close() {
                cerrada.set(true);
            }
        };
        int total = 50_000;

        var r = csv.escribir(
                EXTRACTO,
                escribir -> {
                    for (int i = 0; i < total; i++) {
                        escribir.accept(List.of("Movimiento " + i, "1.00"));
                        if (i == total / 2) {
                            assertThat(salida.size()).isGreaterThan(500_000);
                        }
                    }
                },
                espia);

        assertThat(r.filas()).isEqualTo(total);
        assertThat(cerrada).isFalse();
    }

    @Test
    @DisplayName("rechaza · también se neutralizan el bloque de arriba y los totales")
    void neutralizaTodo() {
        var salida = new ByteArrayOutputStream();
        csv.escribir(
                new Documento(
                        "=T",
                        List.of(new Dato("+E", "@V")),
                        List.of(new Columna("-C", Tipo.TEXTO)),
                        List.of(new Dato("=X", "=Y"))),
                f -> {},
                salida);
        assertThat(salida.toString(StandardCharsets.UTF_8))
                .isEqualTo("\uFEFF'=T\r\n'+E,'@V\r\n\r\n'-C\r\n\r\n'=X,'=Y\r\n");
    }

    @ParameterizedTest
    @DisplayName("inválido: lo que no es un número no pasa por la columna de números, y el error no repite el valor")
    @ValueSource(strings = {"=1+1", "1,50", "1e5", "+1", " 1", "NaN", "1."})
    void numeroInvalido(String valor) {
        assertThatThrownBy(() -> escribir(List.of(List.of("x", valor))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("La celda 2 de la fila 1 no es un numero.");
    }

    @Test
    @DisplayName("correcto: para personas separa con punto y coma y usa coma decimal; el negativo sigue siendo número")
    void paraPersonas() {
        var salida = new ByteArrayOutputStream();
        CsvDeDocumento.paraPersonas().escribir(EXTRACTO, f -> f.accept(List.of("Recarga, por QR", "-1250.00")), salida);
        assertThat(salida.toString(StandardCharsets.UTF_8))
                .contains("Detalle;Importe\r\n\"Recarga, por QR\";-1250,00\r\n", "Total BOB;-10,50\r\n");
    }

    @Test
    @DisplayName("inválido: una fila con otra cantidad de celdas se rechaza; no se corre de columna")
    void filaCorta() {
        assertThatThrownBy(() -> escribir(List.of(List.of("solo una"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("1 celdas y hay 2 columnas");
    }

    @Test
    @DisplayName("inválido: si la salida falla, el error llega y no se devuelve un resumen")
    void salidaRota() {
        var rota = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("sin espacio");
            }
        };
        assertThatThrownBy(() -> csv.escribir(EXTRACTO, f -> {}, rota)).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    @DisplayName("el código de verificación sale al final, neutralizado como cualquier texto")
    void codigoDeVerificacion() {
        var salida = new ByteArrayOutputStream();
        csv.escribir(
                new Documento(
                        "T",
                        List.of(),
                        List.of(new Columna("C", Tipo.TEXTO)),
                        List.of(),
                        Optional.of(new Documento.Verificacion("=ABC", new byte[0]))),
                f -> {},
                salida);
        assertThat(salida.toString(StandardCharsets.UTF_8)).endsWith("Código de verificación,'=ABC\r\n");
    }
}
