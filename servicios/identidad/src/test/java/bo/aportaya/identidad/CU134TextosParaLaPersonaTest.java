package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.CU134AvisarMedida;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida.Vista;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Hechos;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona.Relacion;
import bo.aportaya.identidad.dominio.puertos.EvidenciaDeStepUp;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.MedidasDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-134 · lo que lee la persona de su medida, quien lo escribe, quien lo revisa y desde cuando corre su plazo. */
class CU134TextosParaLaPersonaTest extends EscenarioDeCU134 {

    private static CU134GestionarMedida reales;
    private static CU134ExplicarMedida textosReales;
    private static CU134AvisarMedida avisosReales;
    private static TransactionTemplate servicio;

    /** Lo que se prueba corre con {@code svc_identidad}; el armado de cada caso, no. */
    @BeforeAll
    static void conElRolReal() {
        var fuente = ComoElServicio.conRol("svc_identidad");
        servicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        var datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        var repo = new MedidasDeCuentaRepositorio();
        EvidenciaDeStepUp stepUp = (actor, evidencia, acto, recurso) -> EVIDENCIA.equals(evidencia);
        reales = new CU134GestionarMedida(
                datos, repo, new AccesosRepositorio(), stepUp, new Outbox("identidad"), Reloj.delSistema());
        avisosReales = new CU134AvisarMedida(
                datos, repo, new AccesosRepositorio(), stepUp, new Outbox("identidad"), Reloj.delSistema(), false);
        textosReales = new CU134ExplicarMedida(
                datos, repo, new AccesosRepositorio(), stepUp, new Outbox("identidad"), Reloj.delSistema());
    }

    /** La titular entra con su rol, no con el del personal: la politica de fila los trata distinto. */
    private static ContextoSesion titular(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static UUID cautelar(UUID analista, UUID persona) {
        return proponer(analista, persona, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", true)
                .expediente()
                .id();
    }

    private static Optional<Vista> leer(UUID expediente, UUID quien) {
        return servicio.execute(e -> reales.consultar(expediente, titular(quien), "10.0.0.1"));
    }

    private static void contestar(UUID expediente, UUID persona) {
        servicio.execute(
                e -> reales.descargo(expediente, "Presento mis comprobantes de pago.", List.of(), titular(persona)));
    }

    private static void rechaza(String codigo, Runnable acto) {
        assertThatThrownBy(() -> servicio.executeWithoutResult(e -> acto.run()))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo(codigo));
    }

    /** Todo lo que la persona recibe, sin lo que es propio de cada expediente. */
    private static String loQueLee(Vista v) {
        var e = v.expediente();
        return String.join(
                "|",
                e.causal(),
                e.motivo(),
                e.medida(),
                e.estado(),
                v.textos().toString(),
                v.lineaDeTiempo().toString(),
                String.valueOf(e.fundamentoDecision()),
                String.valueOf(e.propuestaPor()),
                String.valueOf(e.decididaPor()));
    }

    @Test
    @DisplayName(
            "cuadre · la persona lee el motivo claro y los hechos escritos para ella, nunca las notas ni quien decidio")
    void leeLoSuyo() {
        UUID analista = persona();
        UUID ana = persona();
        UUID id = cautelar(analista, ana);
        avisar(id, analista);
        contestar(id, ana);
        UUID responsable = persona();
        Vista interna = decidir(responsable, id, "CONFIRMADA");

        Vista suya = leer(id, ana).orElseThrow();
        assertThat(suya.expediente().motivo())
                .isEqualTo(LoQueLeeLaPersona.motivo("FRAUDE_CON_EVIDENCIA", interna.textos()))
                .isNotEqualTo(LoQueLeeLaPersona.NEUTRO);
        assertThat(suya.textos()).extracting(LoQueLeeLaPersona.Texto::texto).containsExactly(HECHOS, RAZONES);
        assertThat(suya.lineaDeTiempo()).isEmpty();
        assertThat(suya.expediente().fundamentoDecision()).isNull();
        assertThat(suya.expediente().propuestaPor()).isNull();
        assertThat(suya.expediente().decididaPor()).isNull();
        assertThat(suya.toString()).doesNotContain("prevencion de fraude", "se ponderaron", "revision semanal");

        assertThat(interna.expediente().motivo()).contains("prevencion de fraude");
        assertThat(interna.lineaDeTiempo()).isNotEmpty();
        assertThat(interna.expediente().decididaPor()).isEqualTo(responsable);
    }

    @Test
    @DisplayName(
            "cuadre · con relacion con Cumplimiento, sin saberlo o sin clasificar, la persona lee exactamente lo mismo")
    void losTresSeLeenIgual() {
        UUID analista = persona();
        UUID conRelacion = persona();
        UUID noSeSabe = persona();
        UUID sinClasificar = persona();
        UUID a = cautelar(analista, conRelacion);
        UUID b = cautelar(analista, noSeSabe);
        UUID c = cautelar(analista, sinClasificar);
        explicar(a, analista, new Hechos(Relacion.TIENE, null));
        explicar(b, analista, new Hechos(Relacion.NO_SE_SABE, null));

        String neutra = loQueLee(leer(c, sinClasificar).orElseThrow());
        assertThat(neutra).startsWith("SIN_DETALLE|" + LoQueLeeLaPersona.NEUTRO);
        assertThat(loQueLee(leer(a, conRelacion).orElseThrow())).isEqualTo(neutra);
        assertThat(loQueLee(leer(b, noSeSabe).orElseThrow())).isEqualTo(neutra);

        // Una duda posterior alcanza: lo que ya se le explico tambien vuelve al texto general.
        UUID d = cautelar(analista, persona());
        explicar(d, analista, new Hechos(Relacion.NINGUNA, HECHOS));
        explicar(d, analista, new Hechos(Relacion.NO_SE_SABE, null));
        UUID suya = (UUID) dsl.fetchValue("SELECT usuario_id FROM identidad.expediente_medida_cuenta WHERE id = ?", d);
        assertThat(loQueLee(leer(d, suya).orElseThrow())).isEqualTo(neutra);
    }

    @Test
    @DisplayName(
            "rechaza · una medida propuesta sin avisar no existe para la persona, igual que un identificador inventado")
    void sinAvisarNoExiste() {
        UUID analista = persona();
        UUID ana = persona();
        UUID id = proponer(analista, ana, "ABUSO_CONTRA_PARTICIPANTES", "SUSPENSION_TEMPORAL", false)
                .expediente()
                .id();
        assertThat(leer(id, ana)).isEmpty();
        assertThat(leer(UUID.randomUUID(), ana)).isEmpty();
        rechaza("AP-CU134-10", () -> reales.descargo(id, "No deberia saberlo", List.of(), titular(ana)));
        rechaza("AP-CU134-10", () -> reales.descargo(UUID.randomUUID(), "No deberia saberlo", List.of(), titular(ana)));
        avisar(id, analista);
        assertThat(leer(id, ana)).isPresent();
    }

    @Test
    @DisplayName("rechaza · sin un texto revisado por otra persona no se avisa ni se confirma")
    void sinTextoNoHayAviso() {
        UUID analista = persona();
        UUID id = cautelar(analista, persona());
        rechaza("AP-CU134-13", () -> avisosReales.registrar(id, visto(OffsetDateTime.now()), notificaciones()));
        servicio.execute(e -> textosReales.escribir(id, new Hechos(Relacion.NINGUNA, HECHOS), como(analista)));
        rechaza("AP-CU134-13", () -> avisosReales.registrar(id, visto(OffsetDateTime.now()), notificaciones()));
        rechaza("AP-CU134-08", () -> textosReales.revisar(id, true, null, como(analista)));
        rechaza("AP-CU134-14", () -> textosReales.revisar(id, false, " ", como(persona())));
        servicio.execute(e -> textosReales.revisar(id, false, "Falta la fecha", como(persona())));
        rechaza("AP-CU134-13", () -> avisosReales.registrar(id, visto(OffsetDateTime.now()), notificaciones()));
        rechaza("AP-CU134-14", () -> textosReales.escribir(id, new Hechos(Relacion.TIENE, HECHOS), como(analista)));
        rechaza("AP-CU134-13", () -> textosReales.escribir(id, new Hechos(Relacion.NINGUNA, "  "), como(analista)));
    }

    @Test
    @DisplayName("cuadre · una aclaracion no edita: suma un texto, reinicia el plazo y lo ya contestado no la responde")
    void unaAclaracionReiniciaElPlazo() {
        UUID analista = persona();
        UUID ana = persona();
        UUID id = cautelar(analista, ana);
        avisar(id, analista);
        contestar(id, ana);
        OffsetDateTime acuseViejo = OffsetDateTime.now().minusMinutes(1);
        String aclaracion =
                "Aclaramos la fecha: los tres retiros se pidieron el 13 de diciembre, no el 12 como decia antes.";
        explicar(id, analista, new Hechos(Relacion.NINGUNA, aclaracion));

        rechaza(
                "AP-CU134-07",
                () -> reales.decidir(
                        id, "CONFIRMADA", "x".repeat(60), Optional.of(RAZONES), EVIDENCIA, como(persona())));
        rechaza("AP-CU134-13", () -> avisosReales.registrar(id, visto(acuseViejo), notificaciones()));
        servicio.execute(e -> avisosReales.registrar(id, visto(OffsetDateTime.now()), notificaciones()));
        rechaza(
                "AP-CU134-07",
                () -> reales.decidir(
                        id, "CONFIRMADA", "x".repeat(60), Optional.of(RAZONES), EVIDENCIA, como(persona())));
        assertThat(leer(id, ana).orElseThrow().textos())
                .extracting(LoQueLeeLaPersona.Texto::texto)
                .containsExactly(HECHOS, aclaracion);
        contestar(id, ana);
        assertThat(decidir(persona(), id, "CONFIRMADA").expediente().estado()).isEqualTo("DECIDIDA");
        assertThat(rechazaLaBase(
                        "UPDATE identidad.texto_de_medida_cuenta SET texto = texto || ' .' WHERE expediente_medida_cuenta_id = ?",
                        id))
                .contains("R-SEG-21");
    }

    @Test
    @DisplayName("reintento · escribir dos veces lo mismo deja un solo texto; otro distinto espera su turno")
    void escribirDosVeces() {
        UUID analista = persona();
        UUID id = cautelar(analista, persona());
        for (int i = 0; i < 2; i++) {
            servicio.execute(e -> textosReales.escribir(id, new Hechos(Relacion.NINGUNA, HECHOS), como(analista)));
        }
        assertThat(dsl.fetchValue(
                        "SELECT count(*)::int FROM identidad.texto_de_medida_cuenta WHERE expediente_medida_cuenta_id = ?",
                        id))
                .isEqualTo(1);
        rechaza("AP-CU134-14", () -> textosReales.escribir(id, new Hechos(Relacion.NINGUNA, RAZONES), como(analista)));
    }

    @Test
    @DisplayName(
            "rechaza · un expediente viejo, avisado sin textos, no se confirma hasta completarlo y avisar de nuevo")
    void expedienteViejo() {
        UUID analista = persona();
        UUID ana = persona();
        UUID id = cautelar(analista, ana);
        dsl.execute(
                """
                UPDATE identidad.expediente_medida_cuenta
                   SET estado = 'EN_DESCARGO', notificada_en = now() - interval '30 days',
                       fecha_limite_descargo = now() - interval '20 days'
                 WHERE id = ?
                """,
                id);
        rechaza(
                "AP-CU134-13",
                () -> reales.decidir(
                        id, "CONFIRMADA", "x".repeat(60), Optional.of(RAZONES), EVIDENCIA, como(persona())));
        avisar(id, analista);
        assertThat(leer(id, ana).orElseThrow().expediente().fechaLimiteDescargo())
                .isAfter(OffsetDateTime.now());
        contestar(id, ana);
        assertThat(decidir(persona(), id, "CONFIRMADA").expediente().estado()).isEqualTo("DECIDIDA");
    }

    @Test
    @DisplayName("rls · con su rol, la titular lee, contesta y apela lo suyo; otra persona no lee ni contesta lo ajeno")
    void conSuPropioRol() {
        UUID analista = persona();
        UUID ana = persona();
        UUID eva = persona();
        UUID id = cautelar(analista, ana);
        avisar(id, analista);
        assertThat(leer(id, eva)).isEmpty();
        assertThatThrownBy(() -> servicio.execute(
                        e -> reales.descargo(id, "Contesto por otra persona", List.of(), titular(eva))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(e.getMessage()).isEqualTo("No existe ese expediente."));
        contestar(id, ana);
        decidir(persona(), id, "CONFIRMADA");
        assertThatThrownBy(() -> servicio.execute(e -> reales.apelar(id, "Apelo por otra persona", titular(eva))))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(e.getMessage()).isEqualTo("No existe ese expediente."));
        var apelada = servicio.execute(e -> reales.apelar(id, "Apelo: esos retiros los hice yo.", titular(ana)));
        assertThat(apelada.expediente().estado()).isEqualTo("EN_APELACION");
        assertThat(apelada.lineaDeTiempo()).isEmpty();
    }
}
