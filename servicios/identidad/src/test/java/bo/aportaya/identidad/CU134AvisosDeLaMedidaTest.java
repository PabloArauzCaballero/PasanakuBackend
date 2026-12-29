package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU134AvisarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.dominio.AvisoDeMedida;
import bo.aportaya.identidad.dominio.AvisoDeMedida.Hecho;
import bo.aportaya.identidad.dominio.AvisoDeMedida.SinAviso;
import bo.aportaya.identidad.dominio.AvisoDeMedida.Situacion;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Hechos;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Relacion;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-134 (regla 91.4) · desde cuando corre el plazo de la persona, que lo detiene y quien ve los casos que esperan. */
class CU134AvisosDeLaMedidaTest extends EscenarioDeCU134 {

    private static CU134AvisarMedida soloBandeja;
    private static CU134AvisarMedida conCorreo;
    private static CU134AvisarMedida diezDiasDespues;
    private static TransactionTemplate servicio;

    @BeforeAll
    static void conElRolReal() {
        var fuente = ComoElServicio.conRol("svc_identidad");
        servicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        var datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        soloBandeja = avisar(datos, false);
        conCorreo = avisar(datos, true);
        diezDiasDespues = avisar(datos, true, () -> Instant.now().plus(Duration.ofDays(10)));
    }

    private static CU134AvisarMedida avisar(Datos datos, boolean correoAlcanza) {
        return avisar(datos, correoAlcanza, Reloj.delSistema());
    }

    private static CU134AvisarMedida avisar(Datos datos, boolean correoAlcanza, Reloj reloj) {
        return new CU134AvisarMedida(
                datos,
                new MedidasDeCuentaRepositorio(),
                new AccesosRepositorio(),
                (actor, evidencia, acto, recurso) -> false,
                new Outbox("identidad"),
                reloj,
                correoAlcanza);
    }

    private static UUID lista(UUID analista, UUID persona) {
        UUID id = proponer(analista, persona, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", true)
                .expediente()
                .id();
        explicar(id, analista, new Hechos(Relacion.NINGUNA, HECHOS));
        return id;
    }

    private static CU134GestionarMedida.Vista pasa(CU134AvisarMedida como, UUID id, UUID mensaje, Hecho hecho) {
        return pasa(como, id, mensaje, hecho, OffsetDateTime.now());
    }

    private static CU134GestionarMedida.Vista pasa(
            CU134AvisarMedida como, UUID id, UUID mensaje, Hecho hecho, OffsetDateTime cuando) {
        var fuente = hecho == Hecho.CORREO_RECHAZADO ? Optional.of("REBOTE") : Optional.<String>empty();
        return servicio.execute(
                e -> como.registrar(id, new AvisoDeMedida(mensaje, hecho, fuente, cuando), notificaciones()));
    }

    private static String valio(UUID id) {
        return siembra.fetchSingle("SELECT avisada_por FROM identidad.expediente_medida_cuenta WHERE id = ?", id)
                .get(0, String.class);
    }

    private static Optional<Situacion> enLaLista(UUID id) {
        return servicio.execute(e -> soloBandeja.sinAviso(null, 100, como(UUID.randomUUID()))).stream()
                .filter(s -> s.expedienteId().equals(id))
                .map(SinAviso::situacion)
                .findFirst();
    }

    @Test
    @DisplayName("cuadre · el correo aceptado no alcanza mientras este apagado: el plazo corre al verse en la bandeja")
    void soloLaBandeja() {
        UUID id = lista(persona(), persona());
        assertThat(enLaLista(id)).contains(Situacion.SIN_CONFIRMAR);
        var trasElCorreo = pasa(soloBandeja, id, UUID.randomUUID(), Hecho.CORREO_ACEPTADO);
        assertThat(trasElCorreo.expediente().fechaLimiteDescargo()).isNull();
        assertThat(enLaLista(id)).contains(Situacion.SIN_CONFIRMAR);

        var vista = pasa(soloBandeja, id, UUID.randomUUID(), Hecho.VISTO_EN_BANDEJA);
        assertThat(vista.expediente().estado()).isEqualTo("EN_DESCARGO");
        assertThat(vista.expediente().fechaLimiteDescargo()).isAfter(OffsetDateTime.now());
        assertThat(valio(id)).isEqualTo("BANDEJA");
        assertThat(enLaLista(id)).isEmpty();
    }

    @Test
    @DisplayName(
            "cuadre · con el correo encendido vale desde el dia habil siguiente, salvo que antes lo vea en la bandeja")
    void valeElPrimero() {
        UUID id = lista(persona(), persona());
        var porCorreo = pasa(conCorreo, id, UUID.randomUUID(), Hecho.CORREO_ACEPTADO);
        assertThat(porCorreo.expediente().notificadaEn()).isAfter(OffsetDateTime.now());
        assertThat(valio(id)).isEqualTo("CORREO");

        var porBandeja = pasa(conCorreo, id, UUID.randomUUID(), Hecho.VISTO_EN_BANDEJA);
        assertThat(valio(id)).isEqualTo("BANDEJA");
        assertThat(porBandeja.expediente().notificadaEn()).isBeforeOrEqualTo(OffsetDateTime.now());
        pasa(conCorreo, id, UUID.randomUUID(), Hecho.CORREO_ACEPTADO);
        assertThat(valio(id)).isEqualTo("BANDEJA");
    }

    @Test
    @DisplayName("compensa · si ese correo vuelve, el plazo se detiene y el caso regresa a la lista")
    void elCorreoVuelve() {
        UUID id = lista(persona(), persona());
        UUID mensaje = UUID.randomUUID();
        pasa(conCorreo, id, mensaje, Hecho.CORREO_ACEPTADO);
        pasa(conCorreo, id, UUID.randomUUID(), Hecho.CORREO_RECHAZADO);
        assertThat(valio(id)).as("el rechazo de otro mensaje no lo toca").isEqualTo("CORREO");

        var vista = pasa(conCorreo, id, mensaje, Hecho.CORREO_RECHAZADO);
        assertThat(vista.expediente().fechaLimiteDescargo()).isNull();
        assertThat(vista.expediente().notificadaEn()).isNull();
        assertThat(vista.expediente().estado()).isEqualTo("NOTIFICACION_PENDIENTE");
        assertThat(enLaLista(id)).contains(Situacion.CORREO_RECHAZADO);
    }

    @Test
    @DisplayName("compensa · el correo que vuelve no detiene nada si ya lo vio en la bandeja o si ya contesto")
    void noDetieneLoQueYaVale() {
        UUID ana = persona();
        UUID visto = lista(persona(), ana);
        UUID mensaje = UUID.randomUUID();
        pasa(conCorreo, visto, mensaje, Hecho.CORREO_ACEPTADO);
        pasa(conCorreo, visto, UUID.randomUUID(), Hecho.VISTO_EN_BANDEJA);
        pasa(conCorreo, visto, mensaje, Hecho.CORREO_RECHAZADO);
        assertThat(valio(visto)).isEqualTo("BANDEJA");

        UUID eva = persona();
        UUID contestado = lista(persona(), eva);
        UUID otro = UUID.randomUUID();
        pasa(conCorreo, contestado, otro, Hecho.CORREO_ACEPTADO);
        transaccion.execute(e -> medidas.descargo(contestado, "Presento mis pagos.", List.of(), como(eva)));
        pasa(conCorreo, contestado, otro, Hecho.CORREO_RECHAZADO);
        assertThat(valio(contestado)).isEqualTo("CORREO");
    }

    @Test
    @DisplayName("compensa · si el correo vuelve cuando ya lo vio en la bandeja, el plazo corre desde que lo vio")
    void quedaLaBandeja() {
        UUID id = lista(persona(), persona());
        UUID mensaje = UUID.randomUUID();
        var hoy = OffsetDateTime.now().truncatedTo(ChronoUnit.MICROS);
        pasa(diezDiasDespues, id, mensaje, Hecho.CORREO_ACEPTADO, hoy);
        pasa(diezDiasDespues, id, UUID.randomUUID(), Hecho.VISTO_EN_BANDEJA, hoy.plusDays(8));
        assertThat(valio(id)).isEqualTo("CORREO");

        var vista = pasa(diezDiasDespues, id, mensaje, Hecho.CORREO_RECHAZADO, hoy.plusDays(9));
        assertThat(valio(id)).isEqualTo("BANDEJA");
        assertThat(vista.expediente().notificadaEn()).isAtSameInstantAs(hoy.plusDays(8));
        assertThat(vista.expediente().estado()).isEqualTo("EN_DESCARGO");
        assertThat(enLaLista(id)).isEmpty();
    }

    @Test
    @DisplayName("fuera de orden · el rechazo que llega antes que la aceptacion: ese correo nunca hace correr el plazo")
    void rechazadoAntes() {
        UUID id = lista(persona(), persona());
        UUID mensaje = UUID.randomUUID();
        pasa(conCorreo, id, mensaje, Hecho.CORREO_RECHAZADO);
        var vista = pasa(conCorreo, id, mensaje, Hecho.CORREO_ACEPTADO);
        assertThat(vista.expediente().fechaLimiteDescargo()).isNull();
        assertThat(valio(id)).isNull();
        pasa(conCorreo, id, UUID.randomUUID(), Hecho.CORREO_ACEPTADO);
        assertThat(valio(id)).as("otro correo si").isEqualTo("CORREO");
    }

    @Test
    @DisplayName("evento duplicado · el mismo hecho ocho veces a la vez se anota una y no mueve el plazo")
    void elMismoHecho() throws Exception {
        UUID id = lista(persona(), persona());
        UUID mensaje = UUID.randomUUID();
        var aviso = new AvisoDeMedida(mensaje, Hecho.VISTO_EN_BANDEJA, Optional.empty(), OffsetDateTime.now());
        List<Callable<OffsetDateTime>> pedidos = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            var quien = notificaciones();
            pedidos.add(() -> servicio.execute(e -> soloBandeja.registrar(id, aviso, quien))
                    .expediente()
                    .fechaLimiteDescargo());
        }
        try (var hilos = Executors.newFixedThreadPool(8)) {
            List<OffsetDateTime> limites = new ArrayList<>();
            for (var hecho : hilos.invokeAll(pedidos)) {
                limites.add(hecho.get());
            }
            assertThat(limites).doesNotContainNull();
            assertThat(limites.stream().distinct()).hasSize(1);
        }
        assertThat(siembra.fetchSingle(
                                "SELECT count(*)::int FROM identidad.hecho_del_aviso_de_medida WHERE mensaje_id = ?",
                                mensaje)
                        .get(0, Integer.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · un aviso sin texto revisado o con fecha futura no se anota, y a notificaciones no le llega nada de mas")
    void loQueNoSeAnota() {
        UUID id = proponer(persona(), persona(), "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", true)
                .expediente()
                .id();
        assertThat(enLaLista(id)).contains(Situacion.FALTA_EL_TEXTO);
        assertThatThrownBy(() -> pasa(soloBandeja, id, UUID.randomUUID(), Hecho.VISTO_EN_BANDEJA))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU134-13"));
        UUID con = lista(persona(), persona());
        assertThatThrownBy(() -> servicio.execute(e ->
                        soloBandeja.registrar(con, visto(OffsetDateTime.now().plusHours(1)), notificaciones())))
                .isInstanceOf(ErrorDeNegocio.class);
        var vista = pasa(soloBandeja, con, UUID.randomUUID(), Hecho.VISTO_EN_BANDEJA);
        assertThat(vista.expediente().causal()).isEqualTo("SIN_DETALLE");
        assertThat(String.valueOf(vista)).doesNotContain("FRAUDE", "Hallazgo", HECHOS);
        assertThat(rechazaLaBase(
                        """
                        UPDATE identidad.hecho_del_aviso_de_medida SET hecho = 'CORREO_ACEPTADO'
                         WHERE expediente_medida_cuenta_id = ?
                        """,
                        con))
                .contains("R-AUD-01");
        assertThat(rechazaLaBase(
                        "DELETE FROM identidad.hecho_del_aviso_de_medida WHERE expediente_medida_cuenta_id = ?", con))
                .contains("R-AUD-01");
    }

    @Test
    @DisplayName("cuadre · la lista va del que mas espera al que menos, y las paginas no repiten ni saltean")
    void laLista() {
        for (int i = 0; i < 5; i++) {
            lista(persona(), persona());
        }
        var todos = servicio.execute(e -> soloBandeja.sinAviso(null, 100, como(UUID.randomUUID())));
        List<SinAviso> porPagina = new ArrayList<>();
        UUID despues = null;
        while (porPagina.size() < todos.size()) {
            UUID desde = despues;
            var pagina = servicio.execute(e -> soloBandeja.sinAviso(desde, 2, como(UUID.randomUUID())));
            assertThat(pagina).isNotEmpty();
            porPagina.addAll(pagina);
            despues = pagina.getLast().expedienteId();
        }
        assertThat(porPagina).isEqualTo(todos);
        assertThat(todos).isSortedAccordingTo((a, b) -> a.esperaDesde().compareTo(b.esperaDesde()));
    }

    @Test
    @DisplayName(
            "rechaza · R-SEG-35: la base no guarda dos veces el mismo hecho ni un rechazo sin decir de donde salio")
    void laBaseNoLoRepite() {
        UUID id = lista(persona(), persona());
        UUID mensaje = UUID.randomUUID();
        pasa(soloBandeja, id, mensaje, Hecho.CORREO_ACEPTADO);
        String alta =
                """
                INSERT INTO identidad.hecho_del_aviso_de_medida
                    (expediente_medida_cuenta_id, mensaje_id, hecho, ocurrido_en, registrado_en)
                VALUES (?, ?, ?, now(), now())
                """;
        assertThat(rechazaLaBase(alta, id, mensaje, "CORREO_ACEPTADO")).contains("uq_hecho_del_aviso_de_medida");
        assertThat(rechazaLaBase(alta, id, mensaje, "CORREO_RECHAZADO")).contains("ck_hecho_del_aviso_fuente");
    }
}
