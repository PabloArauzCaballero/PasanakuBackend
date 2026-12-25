package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.ExpedienteNoEncontrado;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-12 · las lecturas del expediente (garantia 1.6.0) contra Postgres real y con el ROL REAL del servicio
 * ({@code svc_garantia}): lo que Cumplimiento lee antes de resolver, la cola de pendientes y el limite que pone la RLS.
 */
class CU25LecturaDeExpedienteTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private ConsultarExpediente lectura() {
        return new ConsultarExpediente(
                new Datos(dsl),
                new ExpedienteRepositorio(),
                new LecturaDeExpedientes(),
                new bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia(),
                Reloj.delSistema(),
                5,
                SIN_FERIADOS);
    }

    private static ContextoSesion sesionDe(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    private record Imputacion(UUID expedienteId, UUID imputado) {}

    private Imputacion declarado() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        var salida = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Recordatorios acusados",
                        null,
                        null),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        return new Imputacion(salida.expedienteId(), usuario);
    }

    private void presentar(Imputacion i, String argumento) {
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return expedienteCU.presentarDescargo(
                    new EntradaDescargo(i.expedienteId(), argumento, "[]"), contextoDe(i.imputado()));
        });
    }

    private <T> T comoServicio(java.util.function.Supplier<T> lectura) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return lectura.get();
        });
    }

    @Test
    @DisplayName(
            "rls: D9 · cumplimiento lee el expediente y la cola · queda rastro a nombre del imputado, con origen y sin"
                    + " importes · y sin origen no se lee")
    void dejaRastroDeLaLectura() {
        Imputacion i = declarado();
        presentar(i, "Descargo para el rastro");
        var ctx = sesionDe(fixtura.usuario(), "BACKOFFICE");

        comoServicio(() -> lectura().expediente(i.expedienteId(), ctx, "10.0.0.25"));
        comoServicio(() -> lectura().pendientes(1, 100, ctx, "10.0.0.26"));

        assertThat(((Number) dslFixtura.fetchValue(
                                """
SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?
AND usuario_afectado_id = ? AND tipo_dato = 'HISTORIAL_PAGOS'
""",
                                ctx.usuarioId(),
                                i.imputado()))
                        .intValue())
                .isEqualTo(2);
        String filas = (String) dslFixtura.fetchValue(
                """
SELECT string_agg(row_to_json(r)::text, ' ') FROM comun.registro_acceso_datos r
WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
""",
                ctx.usuarioId(),
                i.imputado());
        assertThat(filas)
                .contains("10.0.0.25")
                .contains("10.0.0.26")
                .contains("CU-25")
                // Sin importes: la cifra suelta 500 (o 500.00), no la subcadena, que aparece por azar en los UUID.
                .doesNotContainPattern("(?<![0-9A-Za-z.-])500(\\.00)?(?![0-9A-Za-z.-])");

        var otro = sesionDe(fixtura.usuario(), "BACKOFFICE");
        assertThatThrownBy(() -> comoServicio(() -> lectura().expediente(i.expedienteId(), otro, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(((Number) dslFixtura.fetchValue(
                                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                                otro.usuarioId()))
                        .intValue())
                .isZero();
    }

    @Test
    @DisplayName(
            "rls: P-12 · cumplimiento lee el expediente con su descargo y su evidencia por referencia, sin el imputado")
    void leeElExpedienteCompleto() {
        Imputacion i = declarado();
        presentar(i, "Ya pague, adjunto comprobante");

        var vista = comoServicio(
                () -> lectura().expediente(i.expedienteId(), sesionDe(fixtura.usuario(), "BACKOFFICE"), "10.0.0.25"));

        assertThat(vista.expedienteId()).isEqualTo(i.expedienteId());
        assertThat(vista.tipo()).isEqualTo("APORTE_IMPAGO");
        assertThat(vista.montoInvolucrado().monto()).isEqualByComparingTo("500.00");
        assertThat(vista.descargo()).isPresent();
        assertThat(vista.descargo().orElseThrow().argumento()).isEqualTo("Ya pague, adjunto comprobante");
        assertThat(vista.descargo().orElseThrow().estado()).isEqualTo("PRESENTADO");
        assertThat(vista.descargo().orElseThrow().resolucion()).isNull();
        assertThat(vista.evidencias()).hasSize(1);
        assertThat(vista.evidencias().get(0).tipo()).isEqualTo("LOG_SISTEMA");
        assertThat(vista.evidencias().get(0).descripcion()).isEqualTo("Recordatorios acusados");
    }

    @Test
    @DisplayName("rls: P-12 · el estado es el CORRIENTE del historial, no el que tenia al detectar")
    void elEstadoEsElCorriente() {
        Imputacion i = declarado();
        presentar(i, "Ya pague");
        comoServicio(() -> expedienteCU.resolverDescargo(
                new EntradaResolucion(i.expedienteId(), true, "El comprobante coincide"),
                sesionDe(fixtura.usuario(), "BACKOFFICE")));

        var vista = comoServicio(
                () -> lectura().expediente(i.expedienteId(), sesionDe(fixtura.usuario(), "BACKOFFICE"), "10.0.0.25"));

        assertThat(vista.estado()).isEqualTo("SUBSANADO");
        assertThat(vista.descargo().orElseThrow().estado()).isEqualTo("ACEPTADO");
        assertThat(vista.descargo().orElseThrow().resolucion()).isEqualTo("El comprobante coincide");
        assertThat(vista.descargo().orElseThrow().resueltoEn()).isNotNull();
    }

    @Test
    @DisplayName("rls: P-12 · un expediente sin descargo se lee con descargo vacio")
    void sinDescargo() {
        Imputacion i = declarado();

        var vista = comoServicio(
                () -> lectura().expediente(i.expedienteId(), sesionDe(fixtura.usuario(), "BACKOFFICE"), "10.0.0.25"));

        assertThat(vista.descargo()).isEmpty();
    }

    @Test
    @DisplayName("rechaza P-12 · 404 (AP-CU25-02): el id inexistente no existe")
    void inexistente() {
        assertThatThrownBy(() -> comoServicio(() -> lectura()
                        .expediente(UUID.randomUUID(), sesionDe(fixtura.usuario(), "BACKOFFICE"), "10.0.0.25")))
                .isInstanceOf(ExpedienteNoEncontrado.class)
                .hasMessageContaining("no existe");
    }

    @Test
    @DisplayName(
            "rechaza P-12 · con el rol real, el organizador no ve el expediente ajeno: responde igual que el inexistente")
    void elOrganizadorNoLoVe() {
        Imputacion i = declarado();
        presentar(i, "Ya pague");

        assertThatThrownBy(() -> comoServicio(() -> lectura()
                        .expediente(i.expedienteId(), sesionDe(fixtura.usuario(), "ORGANIZADOR"), "10.0.0.25")))
                .isInstanceOf(ExpedienteNoEncontrado.class);
    }

    @Test
    @DisplayName("rls: P-12 · la cola trae los pendientes, no los resueltos, y pagina del mas antiguo al mas reciente")
    void colaDePendientes() {
        Imputacion a = declarado();
        presentar(a, "Descargo A");
        Imputacion b = declarado();
        presentar(b, "Descargo B");
        Imputacion resuelto = declarado();
        presentar(resuelto, "Descargo C");
        comoServicio(() -> expedienteCU.resolverDescargo(
                new EntradaResolucion(resuelto.expedienteId(), false, "No coincide"),
                sesionDe(fixtura.usuario(), "BACKOFFICE")));
        var ctx = sesionDe(fixtura.usuario(), "BACKOFFICE");

        var todos = comoServicio(() -> lectura().pendientes(1, 100, ctx, "10.0.0.25"));
        var ids = todos.items().stream()
                .map(ConsultarExpediente.Pendiente::expedienteId)
                .toList();

        assertThat(ids).contains(a.expedienteId(), b.expedienteId()).doesNotContain(resuelto.expedienteId());
        assertThat(ids.indexOf(a.expedienteId())).isLessThan(ids.indexOf(b.expedienteId()));
        assertThat(todos.total()).isGreaterThanOrEqualTo(2);

        var primera = comoServicio(() -> lectura().pendientes(1, 1, ctx, "10.0.0.25"));
        var segunda = comoServicio(() -> lectura().pendientes(2, 1, ctx, "10.0.0.25"));
        assertThat(primera.items()).hasSize(1);
        assertThat(segunda.items()).hasSize(1);
        assertThat(segunda.items().get(0).expedienteId())
                .isNotEqualTo(primera.items().get(0).expedienteId());
        assertThat(primera.total()).isEqualTo(todos.total());
    }

    @Test
    @DisplayName("rechaza P-12 · con el rol real, el organizador no ve ningun pendiente ajeno")
    void elOrganizadorNoVeLaCola() {
        Imputacion i = declarado();
        presentar(i, "Ya pague");

        var visto = comoServicio(
                () -> lectura().pendientes(1, 100, sesionDe(fixtura.usuario(), "ORGANIZADOR"), "10.0.0.25"));

        assertThat(visto.items()).noneMatch(p -> p.expedienteId().equals(i.expedienteId()));
    }
}
