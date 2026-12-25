package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Un aviso del catalogo que nadie manda parece hecho y no sale nunca: asi estuvieron «te acreditamos tu turno» y «tu grupo se
 * completo», apagados en todos los entornos (condicion 96). Cada tipo activo tiene quien lo mande desde este servicio, o figura
 * aca con lo que falta. Uno nuevo sin emisor hace fallar esta prueba, y uno que ya lo tiene, tambien, hasta sacarlo de la lista.
 */
class CatalogoConEmisorTest {

    private static final String EVENTO = "falta que el servicio dueno publique el hecho y se escuche";
    private static final String CUMPLIMIENTO = "espera a Cumplimiento: hay hechos que por ley no se avisan";
    private static final Map<String, String> SIN_EMISOR = new TreeMap<>(Map.ofEntries(
            Map.entry("ACUERDO_EN_VOTACION", EVENTO),
            Map.entry("COBERTURA_APLICADA", EVENTO),
            Map.entry("COMISION_COBRADA", EVENTO),
            Map.entry("CONTRASENA_CAMBIADA", "la persona la cambia en identidad y no se le avisa por aca"),
            Map.entry("CONTRATO_MODIFICADO", EVENTO),
            Map.entry("CUENTA_BLOQUEADA", EVENTO),
            Map.entry("CUENTA_RESTRINGIDA_CUMPLIMIENTO", CUMPLIMIENTO),
            Map.entry("DISPOSITIVO_AUTORIZADO", EVENTO),
            Map.entry("FACTURA_EMITIDA", EVENTO),
            Map.entry("INICIO_SESION_NUEVO_DISPOSITIVO", EVENTO),
            Map.entry("INSIGNIA_OTORGADA", EVENTO),
            Map.entry("INVITACION_A_GRUPO", EVENTO),
            Map.entry("MORA_APLICADA", EVENTO + " (aportes.recargo_generado)"),
            Map.entry("PLAN_REGULARIZACION_APROBADO", EVENTO),
            Map.entry("PROMESA_DE_PAGO_POR_VENCER", EVENTO),
            Map.entry("RECLAMO_RECIBIDO", EVENTO),
            Map.entry("RECLAMO_RESUELTO", EVENTO + " (cumplimiento.reclamo_respondido)"),
            Map.entry("REVERSO_APLICADO", "lo reemplazan APORTE_REVERTIDO y APORTE_ANULADO"),
            Map.entry("REVISION_KYC_REQUERIDA", CUMPLIMIENTO),
            Map.entry("SANCION_NOTIFICADA", EVENTO + " (organizador.sancionado)"),
            Map.entry("SEGUNDO_FACTOR_SOLICITADO", "el codigo lo manda identidad directo"),
            Map.entry("SORTEO_REALIZADO", "retirado: nadie publica el sorteo y el turno se avisa con TURNO_ASIGNADO"),
            Map.entry("TARIFARIO_MODIFICADO", EVENTO + " (tarifas.tarifario_en_preaviso)"),
            Map.entry("TELEFONO_CAMBIADO", EVENTO),
            Map.entry("TICKET_ACTUALIZADO", EVENTO),
            Map.entry("TURNO_PROXIMO", EVENTO)));

    /** Tipos que el codigo arma por partes («RETIRO_» + el paso) y no aparecen escritos enteros. */
    private static final Set<String> ARMADOS = Set.of("RETIRO_", "RETIRO_DEL_NEGOCIO_");

    /** Nombran los tipos sin mandarlos. */
    private static final Set<String> NO_MANDAN = Set.of("AvisoEnPantallaBloqueada.java", "PrioridadDelCorreo.java");

    @Test
    @DisplayName("cada aviso activo del catalogo tiene quien lo mande, o esta anotado con lo que le falta")
    void todosTienenEmisorODeclaranQueFalta() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        Set<String> tipos = new TreeSet<>();
        var semilla = new ObjectMapper()
                .readTree(raiz.resolve("../../infra/seeders/minimos/15-eventos-y-plantillas.json")
                        .normalize()
                        .toFile());
        for (var bloque : semilla.path("bloques")) {
            if ("evento_notificable".equals(bloque.path("tabla").asText())) {
                bloque.path("filas").forEach(f -> {
                    if (f.path("activo").asBoolean()) {
                        tipos.add(f.path("tipo").asText());
                    }
                });
            }
        }
        String codigo;
        try (var archivos = Files.walk(raiz.resolve("src/main/java"))) {
            codigo = archivos.filter(a -> a.toString().endsWith(".java"))
                    .filter(a -> !NO_MANDAN.contains(a.getFileName().toString()))
                    .map(CatalogoConEmisorTest::leer)
                    .collect(Collectors.joining());
        }

        Set<String> sinEmisor = tipos.stream()
                .filter(t -> !codigo.contains('"' + t + '"'))
                .filter(t -> ARMADOS.stream().noneMatch(a -> t.startsWith(a) && codigo.contains('"' + a + '"')))
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(sinEmisor).as("tipos activos que nadie manda").isEqualTo(new TreeSet<>(SIN_EMISOR.keySet()));
    }

    private static String leer(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException ilegible) {
            throw new UncheckedIOException(ilegible);
        }
    }
}
