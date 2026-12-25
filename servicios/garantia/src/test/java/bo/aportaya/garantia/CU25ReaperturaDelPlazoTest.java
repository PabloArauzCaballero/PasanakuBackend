package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado.Resultado;
import bo.aportaya.garantia.aplicacion.VistoEnLaApp;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.CambioDeAcceso.Acceso;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.garantia.infraestructura.LecturaDeMisExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GAR-21 (P1 de R5) · una constancia que deja abierto el plazo levanta lo que se habia restringido por ese expediente. */
class CU25ReaperturaDelPlazoTest extends BaseDeCuentaBloqueada {

    private void abreSuCaso(Caso c, Duration cuando) {
        var consulta = new ConsultarMisExpedientes(
                new Datos(dsl),
                new LecturaDeMisExpedientes(new ExpedienteRepositorio()),
                new LecturaDeExpedientes(),
                firmeza,
                reloj(cuando),
                new VistoEnLaApp(
                        new ExpedienteRepositorio(),
                        firmeza,
                        new Outbox("garantia"),
                        reloj(cuando),
                        SIN_FERIADOS,
                        5,
                        5));
        transaccion.execute(t -> consulta.uno(c.expedienteId(), c.suyo()));
    }

    private int constancias(Caso c) {
        return contar(
                "SELECT count(*)::int FROM garantia.constancia_aviso_expediente WHERE registro_id = ?",
                c.expedienteId());
    }

    private void levantadaPorElPlazo(Caso c) {
        assertThat(restriccionesVivas(c)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.lista_restriccion_interna WHERE registro_origen_id = ? AND retirado_por IS NULL AND motivo_retiro LIKE 'R-GAR-21: %'",
                        c.expedienteId()))
                .isEqualTo(1);
        assertThat(enElHistorial(c, "Se levanto la restriccion. R-GAR-21")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una persona restringida cuando vencio el plazo que vio en la app · Cuando despues se guarda el aviso con una fecha posterior · Entonces puede responder y la restriccion se levanta en la misma operacion")
    void elAvisoReabre() {
        Caso c = sinAviso();
        abreSuCaso(c, Duration.ZERO);
        transaccionDelDueno.execute(t -> dslFixtura.execute(
                RESTRINGIR, c.usuario(), c.expedienteId(), ahora().plusDays(7).toString()));
        assertThat(restriccionesVivas(c)).isEqualTo(1);

        assertThat(registrarA(Duration.ofDays(8), aviso(c, Tipo.DESCARGO_HABILITADO, ahora().plusDays(8))))
                .isEqualTo(Resultado.REGISTRADO);

        assertThat(situacion(c, Duration.ofDays(9))).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        levantadaPorElPlazo(c);
        // Repetirlo cuando ya vencio no levanta la que se ponga despues.
        transaccionDelDueno.execute(t -> dslFixtura.execute(
                RESTRINGIR, c.usuario(), c.expedienteId(), ahora().plusDays(15).toString()));
        registrarA(Duration.ofDays(16), aviso(c, Tipo.DESCARGO_HABILITADO, ahora().plusDays(16)));
        assertThat(restriccionesVivas(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una persona restringida antes de la regla y sin aviso · Cuando abre su caso en la app · Entonces empieza su plazo y la restriccion se levanta")
    void laAppReabre() {
        Caso c = sinAviso();
        restriccionDeAntes(c);
        abreSuCaso(c, Duration.ZERO);
        levantadaPorElPlazo(c);
    }

    @Test
    @DisplayName(
            "Dada una persona con el plazo frenado por una suspension · Cuando abre su caso en la app varias veces · Entonces no se anota ninguna constancia hasta que recupera la cuenta")
    void frenadaNoAnota() {
        Caso c = sinAviso();
        cambia(c, Acceso.RESTRINGIDO, Duration.ZERO);
        abreSuCaso(c, Duration.ofHours(1));
        abreSuCaso(c, Duration.ofHours(2));
        assertThat(constancias(c)).isZero();

        cambia(c, Acceso.COMPLETO, Duration.ofHours(3));
        abreSuCaso(c, Duration.ofHours(4));
        abreSuCaso(c, Duration.ofHours(5));
        assertThat(constancias(c)).isEqualTo(1);
    }
}
