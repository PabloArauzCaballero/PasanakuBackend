package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU210AnularDocumento.Tipo;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura;
import bo.aportaya.erp.aplicacion.CU212ArchivoDeFactura.ArchivoSubido;
import bo.aportaya.erp.aplicacion.RegistroDeArchivosDeFactura;
import bo.aportaya.erp.infraestructura.ArchivosDeFacturaRepositorio;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos;
import bo.aportaya.plataforma.archivos.AmbitoArchivo;
import bo.aportaya.plataforma.archivos.ArchivoGuardado;
import bo.aportaya.plataforma.archivos.ContenidoEntrante;
import bo.aportaya.plataforma.archivos.DestinoDeObjeto;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-212 · El archivo de una factura (R-CTB-58), con el rol real del servicio y un almacen de ensayo. */
class CU212ArchivoDeFacturaTest extends EscenarioDeAnulacion {

    private final AlmacenDeEnsayo almacen = new AlmacenDeEnsayo();
    private final RegistroDeArchivosDeFactura registro = new RegistroDeArchivosDeFactura(
            new Datos(dsl), new ArchivosDeFacturaRepositorio(), new BitacoraDeAccesos(), Reloj.delSistema());
    private final CU212ArchivoDeFactura cu212 = new CU212ArchivoDeFactura(almacen, registro);

    private UUID factura() {
        return transaccion
                .execute(t -> facturaCU.registrar(factura("100.00", enPeriodo(1)), cargador))
                .facturaId();
    }

    private static byte[] pdf(String texto) {
        return ("%PDF-1.7 " + texto).getBytes(StandardCharsets.US_ASCII);
    }

    private List<ArchivoSubido> subir(UUID factura, byte[] datos) {
        return transaccion.execute(t -> cu212.subir(factura, new ByteArrayInputStream(datos), datos.length, cargador));
    }

    private CU212ArchivoDeFactura.Descarga descargar(UUID factura, UUID archivo) {
        return transaccion.execute(t -> cu212.descargar(factura, archivo, tesoreria));
    }

    private int rastros(UUID archivo) {
        return contar(
                """
                SELECT count(*)::int FROM comun.bitacora_evento
                 WHERE entidad = 'archivo_de_factura' AND entidad_id = ? AND accion = 'EXPORTACION' AND actor_usuario_id = ?
                """,
                archivo,
                tesoreria.usuarioId());
    }

    private static void rechazaCon(int numero, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU212-%02d".formatted(numero)));
    }

    @Test
    @DisplayName(
            "Dada una factura cargada · Cuando se sube su PDF y otra persona lo descarga · Entonces recibe los mismos"
                    + " bytes, con su huella, y queda dicho quién lo descargó")
    void subirYDescargar() {
        UUID factura = factura();
        byte[] papel = pdf("factura sintetica");

        var archivos = subir(factura, papel);

        assertThat(archivos).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo("application/pdf");
            assertThat(a.bytes()).isEqualTo(papel.length);
        });
        assertThat(almacen.objetos.keySet()).singleElement().asString().startsWith("s3://factura/" + factura + "/");
        UUID archivo = archivos.get(0).id();
        assertThat(rastros(archivo)).isZero();
        var descarga = descargar(factura, archivo);
        assertThat(descarga.contenido()).isEqualTo(papel);
        assertThat(descarga.hash()).isEqualTo(AlmacenDeEnsayo.huella(papel));
        assertThat(rastros(archivo)).isEqualTo(1);

        // El mismo papel otra vez es el mismo archivo.
        assertThat(subir(factura, papel)).hasSize(1);
        assertThat(transaccion.<List<ArchivoSubido>>execute(t -> cu212.listar(factura, tesoreria)))
                .hasSize(1);
    }

    @Test
    @DisplayName("Dado un archivo que no es PDF, JPG ni PNG, o que pasa de 8 MB · Cuando se sube · Entonces el sistema"
            + " devuelve ARCHIVO_NO_ADMITIDO y no guarda nada")
    void noAdmitidos() {
        UUID factura = factura();
        byte[] justo = new byte[8 * 1024 * 1024];
        System.arraycopy(pdf(""), 0, justo, 0, 9);
        byte[] pasado = java.util.Arrays.copyOf(justo, justo.length + 1);

        for (byte[] malo : List.of(
                "<html><script>1</script>".getBytes(StandardCharsets.US_ASCII),
                new byte[] {0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50},
                new byte[0],
                pasado)) {
            rechazaCon(2, () -> subir(factura, malo));
        }
        assertThat(almacen.objetos).isEmpty();
        assertThat(subir(factura, justo)).hasSize(1);
    }

    @Test
    @DisplayName("Dada una factura con cinco archivos, o anulada · Cuando se sube otro · Entonces se rechaza antes de"
            + " guardarlo")
    void topeYAnulada() {
        UUID factura = factura();
        for (int i = 0; i < 4; i++) {
            subir(factura, pdf("hoja " + i));
        }
        var una = CompletableFuture.supplyAsync(() -> entra(factura, "quinta"));
        var otra = CompletableFuture.supplyAsync(() -> entra(factura, "sexta"));
        assertThat(List.of(una.join(), otra.join())).containsExactlyInAnyOrder(true, false);
        int guardados = almacen.objetos.size();
        rechazaCon(3, () -> subir(factura, pdf("septima")));

        UUID anulada = factura();
        anular(Tipo.FACTURA, anulada);
        rechazaCon(1, () -> subir(anulada, pdf("tarde")));
        rechazaCon(1, () -> subir(UUID.randomUUID(), pdf("de nadie")));
        assertThat(almacen.objetos).hasSize(guardados);
    }

    @Test
    @DisplayName(
            "Dada una factura con cinco archivos · Cuando se repite el quinto · Entonces recibe la misma lista y no se guarda"
                    + " otra copia")
    void repetirElQuinto() {
        UUID factura = factura();
        for (int i = 0; i < 5; i++) {
            subir(factura, pdf("hoja " + i));
        }
        List<ArchivoSubido> antes = transaccion.execute(t -> cu212.listar(factura, tesoreria));

        assertThat(subir(factura, pdf("hoja 4"))).isEqualTo(antes).hasSize(5);
        assertThat(almacen.objetos).hasSize(5);
        // Dos envios a la vez del quinto pasan los dos el control previo: el que llega segundo tampoco es un sexto.
        var repetido = guardado(factura, pdf("hoja 4"));
        transaccion.execute(t -> registro.anotar(factura, repetido, cargador));
        assertThat(contar("SELECT count(*)::int FROM erp.archivo_de_factura WHERE factura_proveedor_id = ?", factura))
                .isEqualTo(5);
    }

    @Test
    @DisplayName(
            "Dada una factura que se anula mientras su archivo sube · Cuando se lo anota · Entonces se rechaza y no queda")
    void anuladaMientrasSube() {
        UUID factura = factura();
        var subiendo = guardado(factura, pdf("en camino"));
        anular(Tipo.FACTURA, factura);

        rechazaCon(1, () -> transaccion.execute(t -> registro.anotar(factura, subiendo, cargador)));
        assertThat(contar("SELECT count(*)::int FROM erp.archivo_de_factura WHERE factura_proveedor_id = ?", factura))
                .isZero();
    }

    private ArchivoGuardado guardado(UUID factura, byte[] datos) {
        return almacen.guardar(
                new ContenidoEntrante(new ByteArrayInputStream(datos), datos.length, null),
                AmbitoArchivo.FACTURA,
                new DestinoDeObjeto(factura.toString(), "factura"));
    }

    private boolean entra(UUID factura, String texto) {
        try {
            subir(factura, pdf(texto));
            return true;
        } catch (ErrorDeNegocio e) {
            return false;
        }
    }

    @Test
    @DisplayName(
            "Dado un archivo que ya no es el que se subió, o que es de otra factura · Cuando se pide · Entonces no se"
                    + " entrega ni deja rastro")
    void noSeEntrega() {
        UUID factura = factura();
        var archivo = subir(factura, pdf("original")).get(0);
        UUID ajena = factura();
        rechazaCon(1, () -> descargar(ajena, archivo.id()));

        almacen.objetos.replaceAll((clave, datos) -> pdf("cambiado"));
        rechazaCon(4, () -> descargar(factura, archivo.id()));
        assertThat(rastros(archivo.id())).isZero();
    }

    @Test
    @DisplayName(
            "Dado el almacén caído · Cuando se sube o se descarga · Entonces el sistema devuelve ALMACEN_NO_DISPONIBLE"
                    + " y no queda una fila que apunte a nada")
    void almacenCaido() {
        UUID factura = factura();
        var archivo = subir(factura, pdf("antes")).get(0);
        almacen.caido = true;

        assertThatThrownBy(() -> subir(factura, pdf("durante"))).isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> descargar(factura, archivo.id())).isInstanceOf(ServicioNoDisponible.class);
        assertThat(contar("SELECT count(*)::int FROM erp.archivo_de_factura WHERE factura_proveedor_id = ?", factura))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza por R-CTB-58: el archivo va en la carpeta de su factura, con su huella, y no se cambia ni se borra")
    void laBase() {
        UUID factura = factura();
        var archivo = subir(factura, pdf("sellado")).get(0);
        String alta =
                """
                INSERT INTO erp.archivo_de_factura
                    (factura_proveedor_id, clave_objeto, hash_sha256, tipo_contenido, tamano_bytes, subido_por, subido_en)
                VALUES (?, ?, ?, 'application/pdf', 1, ?, now())
                """;
        String huella = "a".repeat(64);
        assertThat(rechazaLaBase(alta, factura, "s3://identidad/x/y.pdf", huella, cargador.usuarioId()))
                .contains("R-CTB-58");
        assertThat(rechazaLaBase(
                        alta, factura, "s3://factura/" + factura + "/f.pdf", "sin huella", cargador.usuarioId()))
                .contains("R-CTB-58");
        assertThat(rechazaLaBase(
                        "UPDATE erp.archivo_de_factura SET hash_sha256 = ? WHERE id = ?", huella, archivo.id()))
                .isNotEmpty();
        assertThat(rechazaLaBase("DELETE FROM erp.archivo_de_factura WHERE id = ?", archivo.id()))
                .isNotEmpty();
    }
}
