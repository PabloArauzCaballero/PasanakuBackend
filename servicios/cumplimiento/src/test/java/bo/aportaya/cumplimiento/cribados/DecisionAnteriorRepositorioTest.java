package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPersonas;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-UIF-27 · una coincidencia que una persona ya descarto no vuelve a frenar a nadie mientras no cambie nada; si algo cambia, se
 * revisa de nuevo. Listas y personas SINTETICAS.
 */
class DecisionAnteriorRepositorioTest extends BaseDeCribados {

    private static final String LISTA = "Persona Sintetica Listada|1234567 LP";
    private static final String CLAVE = "clave-sintetica-de-treinta-y-dos-o-mas";

    private DoblesDelCribado fuentes;
    private UUID persona;
    private UUID descartado;

    /** Cuenta abierta, coincidencia fuerte, descartada por una persona y liberada por otra. */
    @BeforeEach
    void yaDescartada() {
        fuentes = new DoblesDelCribado();
        dslFixtura.execute("DELETE FROM cumplimiento.persona_por_cribar");
        persona = usuario();
        fuentes.persona(persona, "Persona Sintetica Listada", "1234567 LP", null);
        calificar("BAJO", 400);
        listaNueva(LISTA, CLAVE);
        descartado = ultimo();
        descartar(descartado, true);
    }

    private void listaNueva(String registros, String clave) {
        new CribarPersonas(
                        new Datos(dslServicio),
                        transaccion,
                        new CribadosRepositorio(),
                        new PersonasPorCribarRepositorio(),
                        freno,
                        frenos,
                        bitacora,
                        control,
                        new FuenteDeListasDoble(true, "D-" + UUID.randomUUID(), registros, ""),
                        fuentes,
                        fuentes,
                        Reloj.delSistema(),
                        clave,
                        CriteriosSinteticos.CRIBADO,
                        200,
                        50)
                .todas();
    }

    private void descartar(UUID cribado, boolean liberada) {
        resolverCon(cribado, "DESCARTADA", usuario());
        if (liberada) {
            transaccion.execute(t -> liberarSalidas.ejecutar(cribado, "homonimo verificado", oficial(usuario())));
        }
    }

    private void calificar(String nivel, int haceDias) {
        dslFixtura.execute(
                """
                UPDATE cumplimiento.calificacion_riesgo_cliente SET vigente_hasta = now() - make_interval(days => ?)
                 WHERE usuario_id = ? AND vigente_hasta IS NULL
                """,
                haceDias,
                persona);
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.calificacion_riesgo_cliente
                    (id, usuario_id, nivel, puntaje_total, nivel_dd_requerido, periodicidad_revision_meses, vigente_desde,
                     proxima_revision, es_automatica)
                VALUES (gen_random_uuid(), ?, ?, 0, 'ESTANDAR', 12, now() - make_interval(days => ?), current_date + 365, true)
                """,
                persona,
                nivel,
                haceDias);
    }

    private UUID ultimo() {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM cumplimiento.cribado_contraparte WHERE usuario_id = ? ORDER BY creado_en DESC LIMIT 1",
                        persona)
                .get(0, UUID.class);
    }

    private String resultado() {
        return dslFixtura
                .fetchOne("SELECT resultado FROM cumplimiento.cribado_contraparte WHERE id = ?", ultimo())
                .get(0, String.class);
    }

    private boolean frenada() {
        return dslFixtura
                .fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM cumplimiento.freno_de_salidas WHERE usuario_id = ? AND liberado_en IS NULL)",
                        persona)
                .get(0, Boolean.class);
    }

    private void seRevisaDeNuevo() {
        assertThat(resultado()).isEqualTo("COINCIDENCIA_POTENCIAL");
        assertThat(frenada()).isTrue();
    }

    @Test
    @DisplayName("lista nueva sin cambios para ella: rige el descarte, no se frena y queda anotado cada vez")
    void nadaCambio() {
        listaNueva(LISTA + ";Alguien Que No Tiene Que Ver|9999999 SC", CLAVE);
        listaNueva(LISTA, CLAVE);
        assertThat(resultado()).isEqualTo("DESCARTE_VIGENTE");
        assertThat(frenada()).isFalse();
        assertThat(dslFixtura
                        .fetchOne(
                                """
                                SELECT count(*)::int FROM cumplimiento.cribado_contraparte c
                                  JOIN comun.bitacora_evento b ON b.entidad_id = c.id AND b.motivo LIKE 'R-UIF-27%'
                                       AND b.valor_nuevo ->> 'decision_previa_id' = c.decision_previa_id::text
                                 WHERE c.usuario_id = ? AND c.decision_previa_id = ?
                                """,
                                persona, descartado)
                        .get(0, Integer.class))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("la vigencia es la configurada: dentro rige, pasada no, y sin el dato la base no reutiliza nada")
    void vigencia() {
        String huella = dslFixtura
                .fetchOne("SELECT huella_coincidencias FROM cumplimiento.cribado_contraparte WHERE id = ?", descartado)
                .get(0, String.class);
        OffsetDateTime resuelto = dslFixtura
                .fetchOne("SELECT resuelto_en FROM cumplimiento.cribado_contraparte WHERE id = ?", descartado)
                .get(0, OffsetDateTime.class);
        var repositorio = new CribadosRepositorio();
        var dentro = resuelto.plusDays(CriteriosSinteticos.DIAS_DE_VIGENCIA).minusSeconds(1);
        var pasada = resuelto.plusDays(CriteriosSinteticos.DIAS_DE_VIGENCIA);
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        Optional<UUID> reutilizado = transaccion.execute(t -> new Datos(dslServicio)
                .conContexto(
                        sistema,
                        dsl -> repositorio.descarteVigente(
                                dsl, persona, huella, dentro, CriteriosSinteticos.DIAS_DE_VIGENCIA)));
        Optional<UUID> vencido = transaccion.execute(t -> new Datos(dslServicio)
                .conContexto(
                        sistema,
                        dsl -> repositorio.descarteVigente(
                                dsl, persona, huella, pasada, CriteriosSinteticos.DIAS_DE_VIGENCIA)));
        assertThat(reutilizado).contains(descartado);
        assertThat(vencido).isEmpty();
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT cumplimiento.fn_uif_descarte_vigente(?, ?, ?::timestamptz)",
                                persona,
                                huella,
                                dentro)
                        .get(0, UUID.class))
                .isNull();
    }

    @Test
    @DisplayName("cambia el registro de la lista, o aparece otro: se revisa de nuevo")
    void cambiaLaLista() {
        listaNueva(LISTA + "|1980-01-01", CLAVE);
        seRevisaDeNuevo();
        descartar(ultimo(), true);
        listaNueva(LISTA + ";Persona Sintetica Listada|7777777 LP", CLAVE);
        seRevisaDeNuevo();
    }

    @Test
    @DisplayName("cambian sus datos, o vuelve a verificar su identidad: se revisa de nuevo")
    void cambiaLaPersona() {
        fuentes.persona(persona, "Persona Sintetica Listadas", "1234567 LP", null);
        listaNueva(LISTA, CLAVE);
        seRevisaDeNuevo();
        descartar(ultimo(), true);
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.persona_por_cribar (usuario_id, verificacion_id, pedido_en, cribada_en)
                VALUES (?, gen_random_uuid(), now(), now())
                """,
                persona);
        listaNueva(LISTA, CLAVE);
        seRevisaDeNuevo();
    }

    @Test
    @DisplayName("sube su nivel de riesgo: se revisa de nuevo; si se mantiene o baja, no")
    void subeElRiesgo() {
        calificar("BAJO", 0);
        listaNueva(LISTA, CLAVE);
        assertThat(resultado()).isEqualTo("DESCARTE_VIGENTE");
        calificar("MEDIO", 0);
        listaNueva(LISTA, CLAVE);
        seRevisaDeNuevo();
    }

    @Test
    @DisplayName("descartada pero sin que la segunda persona devuelva las salidas: no rige")
    void sinLiberar() {
        calificar("ALTO", 0);
        listaNueva(LISTA, CLAVE);
        descartar(ultimo(), false);
        listaNueva(LISTA, CLAVE);
        seRevisaDeNuevo();
    }

    @Test
    @DisplayName("una confirmada nunca se da por resuelta con un descarte anterior")
    void confirmada() {
        calificar("ALTO", 0);
        listaNueva(LISTA, CLAVE);
        resolverCon(ultimo(), "CONFIRMADA", usuario());
        listaNueva(LISTA, CLAVE);
        seRevisaDeNuevo();
    }

    @Test
    @DisplayName("sin la clave, o con otra, nada se da por resuelto: falla del lado de revisar")
    void sinClave() {
        listaNueva(LISTA, "");
        seRevisaDeNuevo();
        listaNueva(LISTA, "otra-clave-sintetica-de-treinta-y-dos-o-mas");
        seRevisaDeNuevo();
    }
}
