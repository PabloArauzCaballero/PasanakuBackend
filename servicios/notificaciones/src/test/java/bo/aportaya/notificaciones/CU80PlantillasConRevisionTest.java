package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.PlantillaNoEncontrada;
import bo.aportaya.notificaciones.aplicacion.RevisarPlantillas;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.RevisionDePlantilla.Propuesta;
import bo.aportaya.notificaciones.dominio.TextoDePlantilla;
import bo.aportaya.notificaciones.infraestructura.PlantillaRepositorio;
import bo.aportaya.notificaciones.infraestructura.RevisionDePlantillasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * L11 · CU-80 with four-eyes review against real Postgres: a proposal is PENDIENTE and never rules; another operator
 * approves (and the previous one stops ruling) or rejects it; the proposer cannot review their own. Synthetic data.
 */
class CU80PlantillasConRevisionTest extends BaseDeNotificaciones {

    private final RevisarPlantillas revision =
            new RevisarPlantillas(new Datos(dsl), new RevisionDePlantillasRepositorio(), Reloj.delSistema());
    private final PlantillaRepositorio plantillas = new PlantillaRepositorio();
    private final ContextoSesion autora = operador();
    private final ContextoSesion revisor = operador();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private static TextoDePlantilla texto(String cuerpo, String... variables) {
        return TextoDePlantilla.de(
                "es-BO",
                null,
                cuerpo,
                java.util.Arrays.stream(variables)
                        .map(v -> new TextoDePlantilla.Variable(v, "string"))
                        .toList());
    }

    private String codigo() {
        return "PL_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private Propuesta proponer(String codigo, String tipoEvento, UUID clave) {
        var nueva = new RevisarPlantillas.PlantillaNueva(
                codigo, tipoEvento, "CORREO", "Prueba sintetica", "UTILITY", texto("Hola {{nombre}}", "nombre"));
        return transaccion.execute(t -> revision.proponerPlantilla(nueva, clave, autora));
    }

    private String rige(String codigo) {
        return plantillas
                .vigentePara(
                        dsl, codigo, Canal.CORREO, "es", OffsetDateTime.now().plusSeconds(1))
                .map(PlantillaRepositorio.Version::cuerpo)
                .orElse("(ninguna)");
    }

    @Test
    @DisplayName(
            "Dado una plantilla nueva propuesta por un operador · Cuando otro operador aprueba su versión · Entonces la plantilla se activa y CU-80 usa ese texto, que mientras estaba PENDIENTE no se usaba")
    void pendienteNoRige() {
        String tipo = "aviso.l11." + UUID.randomUUID().toString().substring(0, 6);
        fixtura.evento(tipo, "SOPORTE", false, "NORMAL");
        String codigo = codigo();

        Propuesta p = proponer(codigo, tipo, UUID.randomUUID());

        assertThat(p.estadoRevision()).isEqualTo("PENDIENTE");
        assertThat(p.version()).isEqualTo(1);
        assertThat(rige(codigo)).isEqualTo("(ninguna)");
        var aprobada = transaccion.execute(t -> revision.aprobar(p.versionId(), revisor));
        assertThat(aprobada.estadoRevision()).isEqualTo("APROBADA");
        assertThat(rige(codigo)).isEqualTo("Hola {{nombre}}");
        assertThat(dslFixtura.fetchValue(
                        "SELECT activa FROM notificaciones.plantilla_mensaje WHERE id = ?", p.plantillaId()))
                .isEqualTo(true);
    }

    @Test
    @DisplayName("rechaza: quien propuso no puede aprobar ni rechazar (AP-CU80-10) y la version sigue PENDIENTE")
    void cuatroOjos() {
        String tipo = "aviso.l11." + UUID.randomUUID().toString().substring(0, 6);
        fixtura.evento(tipo, "SOPORTE", false, "NORMAL");
        Propuesta p = proponer(codigo(), tipo, UUID.randomUUID());

        assertThatThrownBy(() -> transaccion.execute(t -> revision.aprobar(p.versionId(), autora)))
                .isInstanceOf(ErrorDeNegocio.class)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU80-10");
        assertThatThrownBy(() -> transaccion.execute(t -> revision.rechazar(p.versionId(), "no me gusta", autora)))
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU80-10");
        assertThat(transaccion
                        .execute(t -> revision.ver(p.versionId(), revisor))
                        .estadoRevision())
                .isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName(
            "Dado una plantilla vigente con una versión nueva PENDIENTE · Cuando otro operador la aprueba · Entonces la nueva rige y la anterior queda cerrada")
    void editarYAprobar() {
        UUID evento = fixtura.evento(
                "aviso.l11.e" + UUID.randomUUID().toString().substring(0, 5), "SOPORTE", false, "NORMAL");
        String codigo = codigo();
        UUID v1 = fixtura.plantilla(codigo, evento, "CORREO", "Texto viejo");
        UUID plantilla = (UUID)
                dslFixtura.fetchValue("SELECT plantilla_id FROM notificaciones.version_plantilla WHERE id = ?", v1);

        Propuesta v2 = transaccion.execute(
                t -> revision.proponerVersion(plantilla, texto("Texto nuevo {{x}}", "x"), UUID.randomUUID(), autora));
        assertThat(v2.version()).isEqualTo(2);
        assertThat(rige(codigo)).isEqualTo("Texto viejo");

        transaccion.execute(t -> revision.aprobar(v2.versionId(), revisor));

        assertThat(rige(codigo)).isEqualTo("Texto nuevo {{x}}");
        assertThat(dslFixtura.fetchValue(
                        "SELECT vigente_hasta IS NOT NULL FROM notificaciones.version_plantilla WHERE id = ?", v1))
                .isEqualTo(true);
    }

    @Test
    @DisplayName(
            "Dado una versión nueva PENDIENTE · Cuando otro operador la rechaza con motivo · Entonces queda RECHAZADA con su motivo y la vigente sigue rigiendo")
    void rechazar() {
        UUID evento = fixtura.evento(
                "aviso.l11.r" + UUID.randomUUID().toString().substring(0, 5), "SOPORTE", false, "NORMAL");
        String codigo = codigo();
        UUID v1 = fixtura.plantilla(codigo, evento, "CORREO", "Texto viejo");
        UUID plantilla = (UUID)
                dslFixtura.fetchValue("SELECT plantilla_id FROM notificaciones.version_plantilla WHERE id = ?", v1);
        Propuesta v2 =
                transaccion.execute(t -> revision.proponerVersion(plantilla, texto("Otro"), UUID.randomUUID(), autora));

        var rechazada = transaccion.execute(t -> revision.rechazar(v2.versionId(), "  Falta el monto  ", revisor));

        assertThat(rechazada.estadoRevision()).isEqualTo("RECHAZADA");
        assertThat(rechazada.motivoRechazo()).isEqualTo("Falta el monto");
        assertThat(rige(codigo)).isEqualTo("Texto viejo");
        assertThatThrownBy(() -> transaccion.execute(t -> revision.aprobar(v2.versionId(), operador())))
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU80-11");
    }

    @Test
    @DisplayName("reintento: la misma clave no crea dos propuestas; un codigo repetido con otra clave es AP-CU80-08")
    void idempotenteYDuplicado() {
        String tipo = "aviso.l11." + UUID.randomUUID().toString().substring(0, 6);
        fixtura.evento(tipo, "SOPORTE", false, "NORMAL");
        String codigo = codigo();
        UUID clave = UUID.randomUUID();

        Propuesta primera = proponer(codigo, tipo, clave);
        Propuesta segunda = proponer(codigo, tipo, clave);

        assertThat(segunda.versionId()).isEqualTo(primera.versionId());
        assertThat(dslFixtura.fetchValue(
                        "SELECT count(*) FROM notificaciones.version_plantilla WHERE plantilla_id = ?",
                        primera.plantillaId()))
                .isEqualTo(1L);
        assertThatThrownBy(() -> proponer(codigo, tipo, UUID.randomUUID()))
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU80-08");
    }

    @Test
    @DisplayName(
            "rechaza: evento inexistente (AP-CU80-09), variables que no coinciden (AP-CU80-12) y plantilla inexistente (404)")
    void rechazosDeEntrada() {
        assertThatThrownBy(() -> proponer(codigo(), "no.existe", UUID.randomUUID()))
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU80-09");
        assertThatThrownBy(() -> transaccion.execute(t -> revision.proponerVersion(
                        UUID.randomUUID(), texto("Hola {{nombre}}", "otra"), UUID.randomUUID(), autora)))
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU80-12");
        assertThatThrownBy(() -> transaccion.execute(
                        t -> revision.proponerVersion(UUID.randomUUID(), texto("Hola"), UUID.randomUUID(), autora)))
                .isInstanceOf(PlantillaNoEncontrada.class);
    }

    @Test
    @DisplayName(
            "concurrencia: dos revisores aprueban a la vez; uno gana, el otro recibe AP-CU80-11, y queda una sola aprobacion")
    void dosAprobacionesSimultaneas() throws Exception {
        String tipo = "aviso.l11." + UUID.randomUUID().toString().substring(0, 6);
        fixtura.evento(tipo, "SOPORTE", false, "NORMAL");
        Propuesta p = proponer(codigo(), tipo, UUID.randomUUID());
        Callable<String> aprobar = () -> {
            try {
                return transaccion
                        .execute(t -> revision.aprobar(p.versionId(), operador()))
                        .estadoRevision();
            } catch (ErrorDeNegocio e) {
                return e.codigo().valor();
            }
        };

        List<String> resultados;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            resultados = hilos.invokeAll(List.of(aprobar, aprobar)).stream()
                    .map(f -> {
                        try {
                            return f.get();
                        } catch (Exception e) {
                            throw new IllegalStateException(e);
                        }
                    })
                    .toList();
        }

        assertThat(resultados).containsExactlyInAnyOrder("APROBADA", "AP-CU80-11");
        assertThat(dslFixtura.fetchValue(
                        """
                        SELECT count(*) FROM notificaciones.version_plantilla
                         WHERE id = ? AND estado_revision = 'APROBADA' AND revisada_por IS NOT NULL
                        """,
                        p.versionId()))
                .isEqualTo(1L);
    }
}
