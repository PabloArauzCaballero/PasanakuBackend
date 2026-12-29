package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.tarifas.aplicacion.AvisoDeTarifario;
import bo.aportaya.tarifas.aplicacion.AvisoDeTarifario.AvisoGuardado;
import bo.aportaya.tarifas.aplicacion.AvisoDeTarifario.Resultado;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import bo.aportaya.tarifas.infraestructura.CambioTarifarioRepositorio;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · R-TAR-08: el preaviso corre desde que la gente tiene el aviso, no desde que alguien apreto publicar. */
class CU34AvisoDeTarifarioTest extends BaseDeTarifas {

    private static final int DIAS = 30;

    private AvisoDeTarifario avisos;
    private UUID nuevo;
    private bo.aportaya.plataforma.dominio.ContextoSesion ctx;

    /** R-TAR-30: la pone en vigencia alguien distinto de quien la publico. */
    private bo.aportaya.plataforma.dominio.ContextoSesion activa;

    @BeforeEach
    void publicar() {
        avisos = new AvisoDeTarifario(new Datos(dsl), new CambioTarifarioRepositorio(), Reloj.delSistema());
        tarifarioCU = new CU34PublicarTarifario(
                new Datos(dsl), new CambioTarifarioRepositorio(), new Outbox("tarifas"), Reloj.delSistema(), true);
        nuevo = publicado("INCREMENTO", DIAS, 340);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID publicado(String tipoCambio, int dias, int impactados) {
        UUID base =
                fixtura.tarifarioVigente("TAR-" + UUID.randomUUID().toString().substring(0, 8));
        fixtura.activar(base);
        ctx = contextoDe(fixtura.usuario());
        activa = otraPersona();
        var entrada = new EntradaPublicacion(
                base,
                "Version nueva",
                tipoCambio,
                dias,
                ctx.usuarioId(),
                "ACTA-2026-07",
                "https://aportaya.test/tarifario/v2",
                "b".repeat(64),
                "APP",
                false,
                "{}",
                "{}",
                new BigDecimal("1200.00"),
                impactados);
        return transaccion.execute(t -> tarifarioCU.publicar(entrada, ctx)).tarifarioNuevoId();
    }

    private Resultado avisar(UUID tarifario, OffsetDateTime guardadoEn, int cuantos) {
        var aviso = new AvisoGuardado(tarifario, guardadoEn, cuantos, cuantos, UUID.randomUUID());
        return transaccion.execute(t -> avisos.anotar(aviso));
    }

    private static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private OffsetDateTime fechaDelAviso() {
        return dslFixtura
                .fetchOne("SELECT fecha_aviso FROM tarifas.cambio_tarifario WHERE tarifario_nuevo_id = ?", nuevo)
                .get(0, OffsetDateTime.class);
    }

    private OffsetDateTime vigenteDesde() {
        return dslFixtura
                .fetchOne("SELECT vigente_desde FROM catalogo.tarifario WHERE id = ?", nuevo)
                .get(0, OffsetDateTime.class);
    }

    private static int sinAvisar() {
        return dslFixtura
                .fetchOne("SELECT cuantos FROM aportes.fn_ops_tarifarios_sin_aviso()")
                .get(0, Integer.class);
    }

    /** Como si todo hubiera pasado hace {@code dias}. La base no deja correr la fecha del aviso: se apaga en la fixtura. */
    private void retroceder(int dias) {
        dslFixtura.transaction(t -> {
            t.dsl().execute("SET LOCAL session_replication_role = replica");
            t.dsl()
                    .execute(
                            "UPDATE tarifas.cambio_tarifario SET publicado_en = publicado_en - make_interval(days => ?), fecha_aviso = fecha_aviso - make_interval(days => ?) WHERE tarifario_nuevo_id = ?",
                            dias,
                            dias,
                            nuevo);
            t.dsl()
                    .execute(
                            "UPDATE catalogo.tarifario SET vigente_desde = vigente_desde - make_interval(days => ?) WHERE id = ?",
                            dias,
                            nuevo);
        });
    }

    @Test
    @DisplayName(
            "rechaza R-TAR-08: publicar no es avisar; sin constancia del aviso no rige nunca, aunque pasen los dias")
    void sinAviso() {
        assertThat(fechaDelAviso()).isNull();
        retroceder(DIAS + 60);
        assertThat(sinAvisar()).as("la alarma lo ve").isPositive();

        assertThatThrownBy(() -> transaccion.execute(t -> tarifarioCU.ponerVigente(nuevo, activa)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("todavía no se cumple");
        assertThat(rechazaLaBase("UPDATE catalogo.tarifario SET estado = 'VIGENTE' WHERE id = '%s'".formatted(nuevo)))
                .contains("R-TAR-08");
    }

    @Test
    @DisplayName("cuadre: los dias se cuentan desde la ultima persona avisada, y la vigencia se corre para mas tarde")
    void desdeElAviso() {
        OffsetDateTime publicada = vigenteDesde();
        OffsetDateTime ultimaPersona = ahora();

        assertThat(avisar(nuevo, ultimaPersona, 1200)).isEqualTo(Resultado.ANOTADO);

        assertThat(fechaDelAviso().toInstant())
                .isAfterOrEqualTo(ultimaPersona.toInstant())
                .isBeforeOrEqualTo(ahora().plusSeconds(5).toInstant());
        assertThat(vigenteDesde().toInstant())
                .isEqualTo(fechaDelAviso().plusDays(DIAS).toInstant())
                .isAfter(publicada.toInstant());
        assertThat(contar(
                        "SELECT usuarios_notificados FROM tarifas.cambio_tarifario WHERE tarifario_nuevo_id = ?",
                        nuevo))
                .isEqualTo(1200);

        retroceder(DIAS - 1);
        assertThatThrownBy(() -> transaccion.execute(t -> tarifarioCU.ponerVigente(nuevo, activa)))
                .hasMessageContaining("todavía no se cumple");
        retroceder(2);
        transaccion.execute(t -> tarifarioCU.ponerVigente(nuevo, activa));
        assertThat(contar("SELECT count(*)::int FROM catalogo.tarifario WHERE id = ? AND estado = 'VIGENTE'", nuevo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("evento duplicado: un segundo aviso no mueve la fecha ni la vigencia")
    void segundoAviso() {
        OffsetDateTime primero = ahora();
        int esperando = sinAvisar();
        avisar(nuevo, primero, 10);
        OffsetDateTime anotada = fechaDelAviso();
        OffsetDateTime vigencia = vigenteDesde();
        assertThat(sinAvisar()).isEqualTo(esperando - 1);

        assertThat(avisar(nuevo, ahora(), 11)).isEqualTo(Resultado.YA_ANOTADO);

        assertThat(fechaDelAviso()).isEqualTo(anotada);
        assertThat(vigenteDesde()).isEqualTo(vigencia);
    }

    @Test
    @DisplayName("rechaza un aviso que no llego a todos, con una fecha imposible o de un tarifario que no existe")
    void increibles() {
        assertThatThrownBy(() -> new AvisoGuardado(nuevo, ahora(), 10, 9, UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> avisar(nuevo, ahora().minusDays(1), 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> avisar(nuevo, ahora().plusHours(1), 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> avisar(UUID.randomUUID(), ahora(), 1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(fechaDelAviso()).isNull();
    }

    @Test
    @DisplayName("rechaza 0 avisados aunque quien publico no diga a cuantos alcanza; una reduccion no espera aviso")
    void bordes() {
        nuevo = publicado("INCREMENTO", DIAS, 0);
        assertThatThrownBy(() -> avisar(nuevo, ahora(), 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(fechaDelAviso()).isNull();
        assertThat(avisar(nuevo, ahora(), 1)).isEqualTo(Resultado.ANOTADO);

        UUID reduccion = publicado("REDUCCION", 0, 340);
        assertThat(avisar(reduccion, ahora(), 5)).isEqualTo(Resultado.SIN_PREAVISO);
        transaccion.execute(t -> tarifarioCU.ponerVigente(reduccion, activa));
    }

    @Test
    @DisplayName("cuadre, limite: ALR-76 calla con un precio recien publicado y suena pasada una hora sin su aviso")
    void alarmaSinAviso() {
        assertThat(alarmaDePrecio()).as("recien publicado").isZero();

        retroceder(1);

        assertThat(alarmaDePrecio()).as("un dia sin aviso").isPositive();
        avisar(nuevo, ahora(), 10);
    }

    /** El detector de reglas.yml, con el rol que lo consulta. */
    private int alarmaDePrecio() {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE rol_alarmas");
            return dsl.fetchSingle(
                            "SELECT CASE WHEN desde < now() - interval '1 hour' THEN cuantos ELSE 0 END FROM aportes.fn_ops_tarifarios_sin_aviso()")
                    .get(0, Integer.class);
        });
    }

    @Test
    @DisplayName("cuadre: lo que se publica lleva justo lo que notificaciones exige en el pacto")
    void pacto() throws IOException {
        var json = new ObjectMapper();
        var pacto = json.readTree(
                Path.of("..", "..", "contratos", "pactos", "tarifas-notificaciones-tarifario-en-preaviso.json")
                        .toFile());
        var emitido = dslFixtura.fetchOne(
                "SELECT payload::text, agregado FROM tarifas.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                nuevo,
                pacto.path("tipo").asText());
        var carga = json.readTree(emitido.get(0, String.class));

        var campos = new ArrayList<String>();
        carga.fieldNames().forEachRemaining(campos::add);
        var delEjemplo = new ArrayList<String>();
        pacto.path("ejemplo").fieldNames().forEachRemaining(delEjemplo::add);
        assertThat(campos).containsExactlyInAnyOrderElementsOf(delEjemplo);
        assertThat(carga.path("tarifarioId").asText()).isEqualTo(nuevo.toString());
        assertThat(OffsetDateTime.parse(carga.path("entraEnVigencia").asText()).toInstant())
                .isEqualTo(vigenteDesde().toInstant());
        assertThat(emitido.get(1, String.class))
                .isEqualTo(pacto.path("agregado").asText());
    }
}
