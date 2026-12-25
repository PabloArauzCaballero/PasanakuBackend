package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado.Resultado;
import bo.aportaya.garantia.aplicacion.RegistrarCambioDeAcceso;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.CambioDeAcceso;
import bo.aportaya.garantia.dominio.CambioDeAcceso.Acceso;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GAR-22 (P1 de R3) · quien no puede entrar a su cuenta no puede defenderse: su plazo se frena. */
class CU25CuentaBloqueadaTest extends BaseDeCuentaBloqueada {

    @Test
    @DisplayName(
            "Dada una persona con el plazo corriendo · Cuando su cuenta se bloquea por seguridad y pasa la fecha limite · Entonces el expediente no queda firme ni se la puede restringir, tampoco escribiendo directo en la base")
    void seFrena() {
        Caso bloqueada = conPlazoCorriendo();
        Caso libre = conPlazoCorriendo();
        cambia(bloqueada, Acceso.NINGUNO, Duration.ofDays(1));
        cambia(libre, Acceso.COMPLETO, Duration.ofDays(1));

        assertThat(situacion(bloqueada, UN_MES)).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        assertThat(situacion(libre, UN_MES)).as("sin bloqueo corre igual").isEqualTo(Situacion.FIRME);
        assertThat(rechazaLaBase(
                        RESTRINGIR,
                        bloqueada.usuario(),
                        bloqueada.expedienteId(),
                        ahora().plus(UN_MES).toString()))
                .contains("R-GAR-21");
        assertThat(rechazaLaBase(
                        RESTRINGIR,
                        libre.usuario(),
                        libre.expedienteId(),
                        ahora().plus(UN_MES).toString()))
                .isEmpty();
        assertThat(enElHistorial(bloqueada, "La persona no puede entrar a su cuenta"))
                .isEqualTo(1);
        assertThat(avisosPorVolver(bloqueada, "garantia.incumplimiento_declarado"))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un plazo que ya habia vencido · Cuando despues se bloquea la cuenta · Entonces el expediente sigue firme y no se vuelve a avisar")
    void loVencidoAntes() {
        Caso c = conPlazoCorriendo();
        cambia(c, Acceso.NINGUNO, Duration.ofDays(20));
        cambia(c, Acceso.COMPLETO, Duration.ofDays(21));

        assertThat(situacion(c, UN_MES)).isEqualTo(Situacion.FIRME);
        assertThat(avisosPorVolver(c, "garantia.incumplimiento_declarado")).isZero();
        assertThat(enElHistorial(c, "La persona")).isZero();
    }

    @Test
    @DisplayName(
            "Dada una cuenta bloqueada con el plazo frenado · Cuando la persona recupera el acceso · Entonces se le avisa de nuevo una sola vez y el plazo corre entero desde ese aviso")
    void alVolver() {
        Caso c = conPlazoCorriendo();
        cambia(c, Acceso.NINGUNO, Duration.ofDays(1));
        // El aviso que se guardo mientras no podia entrar tampoco vale.
        registrarA(Duration.ofDays(2), aviso(c, Tipo.DESCARGO_HABILITADO, ahora().plusDays(2)));
        cambia(c, Acceso.RESTRINGIDO, Duration.ofDays(15));
        cambia(c, Acceso.COMPLETO, Duration.ofDays(20));
        cambia(c, Acceso.COMPLETO, Duration.ofDays(22));

        assertThat(avisosPorVolver(c, "garantia.incumplimiento_declarado")).isEqualTo(1);
        assertThat(enElHistorial(c, "La persona recupero su cuenta")).isEqualTo(1);
        assertThat(situacion(c, UN_MES)).as("falta el aviso nuevo").isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);

        assertThat(registrarA(Duration.ofDays(21), aviso(c, Tipo.DESCARGO_HABILITADO, ahora().plusDays(21))))
                .isEqualTo(Resultado.REGISTRADO);
        assertThat(registrarA(Duration.ofDays(24), aviso(c, Tipo.DESCARGO_HABILITADO, ahora().plusDays(24))))
                .as("repetirlo no estira el plazo")
                .isEqualTo(Resultado.YA_CONSTABA);
        assertThat(situacion(c, Duration.ofDays(25))).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        assertThat(situacion(c, UN_MES)).isEqualTo(Situacion.FIRME);
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO garantia.constancia_aviso_expediente
                            (registro_id, tipo, origen, guardado_en, limite, evento_id, registrada_en)
                        VALUES (?, 'DESCARGO_HABILITADO', 'AVISO', now() + interval '23 days',
                                now() + interval '60 days', gen_random_uuid(), now() + interval '23 days')
                        """,
                        c.expedienteId()))
                .contains("ya tiene una constancia que vale");
    }

    @Test
    @DisplayName(
            "Dado un descargo rechazado con el plazo de apelacion corriendo · Cuando la cuenta se bloquea y se recupera · Entonces se avisa de nuevo el rechazo y el plazo para apelar empieza entero")
    void laApelacion() {
        Caso c = conPlazoCorriendo();
        rechazarElDescargo(c);
        registrar(aviso(c, Tipo.DESCARGO_RESUELTO, ahora()));
        cambia(c, Acceso.NINGUNO, Duration.ofDays(1));
        assertThat(situacion(c, UN_MES)).isEqualTo(Situacion.EN_PLAZO_DE_APELACION);

        cambia(c, Acceso.COMPLETO, Duration.ofDays(20));

        assertThat(avisosPorVolver(c, "garantia.descargo_resuelto")).isEqualTo(1);
        assertThat(avisosPorVolver(c, "garantia.incumplimiento_declarado")).isZero();
        registrarA(Duration.ofDays(21), aviso(c, Tipo.DESCARGO_RESUELTO, ahora().plusDays(21)));
        assertThat(situacion(c, Duration.ofDays(25))).isEqualTo(Situacion.EN_PLAZO_DE_APELACION);
        assertThat(situacion(c, UN_MES)).isEqualTo(Situacion.FIRME);
    }

    @Test
    @DisplayName(
            "Dados los cambios de acceso de una cuenta · Cuando llegan repetidos o desordenados · Entonces cada uno se anota una vez y vale el mas nuevo por su fecha")
    void repetidosYDesordenados() {
        Caso c = conPlazoCorriendo();
        var bloqueo = new CambioDeAcceso(
                UUID.randomUUID(), UUID.randomUUID(), c.usuario(), Acceso.NINGUNO, ahora().plusDays(1));
        // Primero llega la vuelta; el bloqueo, dos dias despues.
        assertThat(cambia(c, Acceso.COMPLETO, Duration.ofDays(3)))
                .isEqualTo(RegistrarCambioDeAcceso.Resultado.REGISTRADO);
        assertThat(avisosPorVolver(c, "garantia.incumplimiento_declarado")).isZero();
        assertThat(procesar(bloqueo, Duration.ofDays(5))).isEqualTo(RegistrarCambioDeAcceso.Resultado.REGISTRADO);
        assertThat(procesar(bloqueo, Duration.ofDays(5))).isEqualTo(RegistrarCambioDeAcceso.Resultado.DUPLICADO);
        var repeticion =
                new CambioDeAcceso(UUID.randomUUID(), UUID.randomUUID(), c.usuario(), Acceso.NINGUNO, bloqueo.desde());
        assertThat(procesar(repeticion, Duration.ofDays(6))).isEqualTo(RegistrarCambioDeAcceso.Resultado.YA_CONSTABA);

        assertThat(avisosPorVolver(c, "garantia.incumplimiento_declarado")).isEqualTo(1);
        assertThat(situacion(c, UN_MES)).as("la constancia vieja no vale").isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        assertThat(contar("SELECT count(*)::int FROM garantia.acceso_de_persona WHERE usuario_id = ?", c.usuario()))
                .isEqualTo(2);
        assertThatThrownBy(() -> llega(c, Acceso.NINGUNO, Duration.ofDays(400), Duration.ZERO))
                .as("una fecha futura no entra")
                .hasStackTraceContaining("ck_acceso_de_persona_no_futuro");
        assertThat(rechazaLaBase("DELETE FROM garantia.acceso_de_persona WHERE usuario_id = ?", c.usuario()))
                .isNotEmpty();
    }
}
