package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.DescargarTablero;
import bo.aportaya.auditoria.aplicacion.EscribirArchivo;
import bo.aportaya.auditoria.dominio.Publico;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-98 · el archivo del tablero: lo oculto sale sin numero, y lo de otra area no sale. */
class CU98ArchivoDelTableroTest extends BaseDeAuditoria {

    private static final String PERIODO = "2024-03";

    private String archivo(EscribirArchivo.Formato formato, Set<String> duenos) {
        var descarga = new DescargarTablero(tableroCU, new EscribirArchivo(10));
        byte[] bytes = transaccion.execute(t -> descarga.ejecutar(PERIODO, formato, contexto(), duenos, Publico.AREAS));
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName(
            "Dado un indicador que la pantalla oculta · Cuando se baja el tablero en archivo · Entonces sale sin número y con su motivo")
    void ocultoSaleOculto() {
        String visto = "ARCHIVO_VISTO";
        String oculto = "ARCHIVO_OCULTO";
        String ajeno = "ARCHIVO_AJENO";
        UUID uno = fixtura.definicion(visto, "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
        UUID dos = fixtura.definicion(oculto, "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
        UUID tres = fixtura.definicion(ajeno, "NEGOCIO", "MAYOR_ES_MEJOR", 5, "v1");
        fixtura.indicador(uno, visto, PERIODO, "41.17", null, 500, false);
        fixtura.indicador(dos, oculto, PERIODO, "73.29", null, 1, false);
        fixtura.indicador(tres, ajeno, PERIODO, "88.01", null, 500, false);
        var duenos = Set.of("Riesgos");
        var pantalla = transaccion.execute(t -> tableroCU.ejecutar(
                new bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.EntradaTablero(
                        PERIODO, "GLOBAL", java.util.Optional.empty(), 1),
                contexto(),
                duenos,
                Publico.AREAS));

        String csv = archivo(EscribirArchivo.Formato.CSV, duenos);

        assertThat(pantalla.indicadores())
                .filteredOn(i -> i.codigo().equals(oculto))
                .allMatch(i -> i.valor().isEmpty() && i.oculto().isPresent());
        assertThat(csv).contains("archivo oculto;;").contains("Oculto:").doesNotContain("73,29");
        assertThat(csv).doesNotContain("archivo ajeno", "88,01");
    }

    @Test
    @DisplayName("Dado el tablero de un período · Cuando se pide en PDF · Entonces el archivo es un PDF")
    void pdf() {
        assertThat(archivo(EscribirArchivo.Formato.PDF, Set.of("Riesgos"))).startsWith("%PDF-");
    }
}
