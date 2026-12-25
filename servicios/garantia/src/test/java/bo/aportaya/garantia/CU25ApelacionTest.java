package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaResolucionDeApelacion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S6.M2 · Cuatro ojos reales en la apelacion, contra Postgres real: quien resolvio el descargo no resuelve la
 * apelacion (caso de uso Y trigger R-GAR-17 en la base), ni el imputado; solo apela el imputado, una vez, y dentro del
 * plazo. Matriz negativa: tercero, mismo resolutor, imputado, sin descargo rechazado, plazo vencido, doble resolucion.
 */
class CU25ApelacionTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID usuario, UUID expedienteId, ContextoSesion suyo, ContextoSesion quienResolvioElDescargo) {}

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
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
                        Dinero.de("300.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                ComoElServicio.operador(gestor)));
        RELOJ.desplazar(Duration.ZERO);
        return new Caso(usuario, expediente.expedienteId(), contextoDe(usuario), gestor);
    }

    private Caso conDescargoRechazado() {
        Caso c = caso();
        transaccion.execute(t -> expedienteCU.presentarDescargo(
                new EntradaDescargo(c.expedienteId(), "Pague por otro medio", "[]"), c.suyo()));
        transaccion.execute(t -> expedienteCU.resolverDescargo(
                new EntradaResolucion(c.expedienteId(), false, "El comprobante no coincide"),
                ComoElServicio.operador(c.quienResolvioElDescargo())));
        return c;
    }

    private void apelar(Caso c) {
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "Hay un error"), c.suyo()));
    }

    private void seRechaza(Runnable accion, String mensaje) {
        assertThatThrownBy(accion::run).isInstanceOf(ErrorDeNegocio.class).hasMessageContaining(mensaje);
    }

    @Test
    @DisplayName(
            "Dado un descargo rechazado y apelado por el imputado · Cuando otra persona resuelve la apelación · Entonces queda registrada quién la resolvió, la sanción queda firme si se rechaza y se emite apelacion_resuelta")
    void otraPersonaResuelve() {
        Caso c = conDescargoRechazado();
        apelar(c);
        ContextoSesion otra = contextoDe(fixtura.usuario());

        var salida = transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expedienteId(), false, "Sin prueba nueva"),
                ComoElServicio.operador(otra)));

        assertThat(salida.estado()).isEqualTo("RECHAZADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.apelacion_sancion a JOIN garantia.sancion s ON s.id = a.sancion_id
                        WHERE s.registro_id = ? AND a.resuelta_por = ? AND a.estado = 'RECHAZADA'
                        """,
                        c.expedienteId(),
                        otra.usuarioId()))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.apelacion_resuelta'
                        AND payload::jsonb->>'expedienteId' = ?
                        """,
                        c.expedienteId().toString()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · quien resolvio el descargo no puede resolver la apelacion (caso de uso)")
    void mismoResolutorEnElCasoDeUso() {
        Caso c = conDescargoRechazado();
        apelar(c);

        seRechaza(
                () -> transaccion.execute(t -> apelacionCU.resolver(
                        new EntradaResolucionDeApelacion(c.expedienteId(), true, "Me doy la razon"),
                        ComoElServicio.operador(c.quienResolvioElDescargo()))),
                "otra persona");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.apelacion_sancion a JOIN garantia.sancion s ON s.id = a.sancion_id
                        WHERE s.registro_id = ? AND a.estado = 'PRESENTADA'
                        """,
                        c.expedienteId()))
                .as("la apelacion sigue abierta")
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · la base tambien lo frena: un UPDATE directo con el mismo resolutor viola R-GAR-17")
    void mismoResolutorEnLaBase() {
        Caso c = conDescargoRechazado();
        apelar(c);

        String error = rechazaLaBase(
                """
                UPDATE garantia.apelacion_sancion SET resuelta_por = ?, estado = 'ACEPTADA', resuelta_en = now(),
                       resolucion = 'x'
                 WHERE sancion_id IN (SELECT id FROM garantia.sancion WHERE registro_id = ?)
                """,
                c.quienResolvioElDescargo().usuarioId(),
                c.expedienteId());

        assertThat(error).contains("R-GAR-17");
    }

    @Test
    @DisplayName("rechaza · el imputado no resuelve su propia apelacion")
    void imputadoNoResuelve() {
        Caso c = conDescargoRechazado();
        apelar(c);

        seRechaza(
                () -> transaccion.execute(t -> apelacionCU.resolver(
                        new EntradaResolucionDeApelacion(c.expedienteId(), true, "Me absuelvo"),
                        ComoElServicio.operador(c.suyo()))),
                "no puede ser el imputado");
    }

    @Test
    @DisplayName("rechaza · apela solo el imputado; para un tercero el expediente es ajeno (404, D4)")
    void apelaUnTercero() {
        Caso c = conDescargoRechazado();
        ContextoSesion tercero = contextoDe(fixtura.usuario());

        seRechaza(
                () -> transaccion.execute(
                        t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "Apelo por el"), tercero)),
                "no existe");
        assertThat(contar("SELECT count(*)::int FROM garantia.sancion WHERE registro_id = ?", c.expedienteId()))
                .as("no se abrio ninguna sancion por la apelacion de un tercero")
                .isZero();
    }

    @Test
    @DisplayName("rechaza · sin descargo rechazado no hay que apelar (sin descargo, y con descargo aceptado)")
    void sinDescargoRechazado() {
        Caso sinDescargo = caso();
        seRechaza(
                () -> transaccion.execute(t -> apelacionCU.apelar(
                        new EntradaApelacion(sinDescargo.expedienteId(), "Apelo"), sinDescargo.suyo())),
                "descargo rechazado");

        Caso aceptado = caso();
        transaccion.execute(t -> expedienteCU.presentarDescargo(
                new EntradaDescargo(aceptado.expedienteId(), "Pague", "[]"), aceptado.suyo()));
        transaccion.execute(t -> expedienteCU.resolverDescargo(
                new EntradaResolucion(aceptado.expedienteId(), true, "Verificado"),
                ComoElServicio.operador(aceptado.quienResolvioElDescargo())));
        seRechaza(
                () -> transaccion.execute(t ->
                        apelacionCU.apelar(new EntradaApelacion(aceptado.expedienteId(), "Apelo"), aceptado.suyo())),
                "descargo rechazado");
    }

    @Test
    @DisplayName("rechaza · apelar vencido el plazo de apelacion")
    void plazoVencido() {
        Caso c = conDescargoRechazado();
        RELOJ.desplazar(PLAZO_DE_APELACION.plusHours(1));

        seRechaza(
                () -> transaccion.execute(
                        t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "Tarde"), c.suyo())),
                "plazo para apelar vencio");
    }

    @Test
    @DisplayName("reintento · repetir la apelacion devuelve la misma (idempotente); resolver dos veces se rechaza")
    void idempotenciaYDobleResolucion() {
        Caso c = conDescargoRechazado();
        var primera =
                transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "A"), c.suyo()));
        var segunda =
                transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(c.expedienteId(), "B"), c.suyo()));
        assertThat(segunda.apelacionId()).isEqualTo(primera.apelacionId());
        assertThat(segunda.esNueva()).isFalse();

        ContextoSesion otra = contextoDe(fixtura.usuario());
        transaccion.execute(t -> apelacionCU.resolver(
                new EntradaResolucionDeApelacion(c.expedienteId(), false, "No"), ComoElServicio.operador(otra)));
        seRechaza(
                () -> transaccion.execute(t -> apelacionCU.resolver(
                        new EntradaResolucionDeApelacion(c.expedienteId(), true, "Ahora si"),
                        ComoElServicio.operador(contextoDe(fixtura.usuario())))),
                "ya fue resuelta");
    }

    @Test
    @DisplayName("rechaza · resolver sin apelacion se rechaza con su codigo")
    void sinApelacion() {
        Caso c = conDescargoRechazado();
        seRechaza(
                () -> transaccion.execute(t -> apelacionCU.resolver(
                        new EntradaResolucionDeApelacion(c.expedienteId(), true, "x"),
                        ComoElServicio.operador(contextoDe(fixtura.usuario())))),
                "no tiene apelacion");
    }
}
