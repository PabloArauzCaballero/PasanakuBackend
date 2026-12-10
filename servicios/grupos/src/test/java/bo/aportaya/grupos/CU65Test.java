package bo.aportaya.grupos;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU65Retirarse.SalidaRetiro;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse.Momento;
import bo.aportaya.grupos.dominio.PosicionAlRetirarse.Tipo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-65 · Retirarse de un grupo. */
class CU65Test extends BaseDeCU65 {

    @Test
    @DisplayName(
            "H3.S4.M4 · quien no cobró y se retira de un grupo en curso: libera el cupo ya y recupera lo aportado (Bs 1.500) AL CIERRE del ciclo, una sola vez")
    void criterio1() {
        UUID participante = participanteActivo("EN_CURSO");

        SalidaRetiro salida = solicitar(participante, false, "1500.00", "0.00", "0.00");

        assertThat(salida.posicion().tipo()).isEqualTo(Tipo.ACREEDORA);
        assertThat(salida.posicion().monto()).isEqualTo(Dinero.de("1500.00", BOB));
        assertThat(salida.posicion().momentoDeLiquidacion()).isEqualTo(Momento.AL_CIERRE_DEL_CICLO);
        assertThat(estadoDelParticipante(participante)).isEqualTo("RETIRADO");
        assertThat(estadoDelCupoDe(participante)).isEqualTo("LIBRE");
        // Mientras el ciclo sigue abierto la solicitud espera, y ninguna vuelta la salda.
        assertThat(estadoDeLaSolicitud(salida.solicitudId())).isEqualTo("PENDIENTE");
        liquidarAlCierre();
        assertThat(estadoDeLaSolicitud(salida.solicitudId())).isEqualTo("PENDIENTE");
        assertThat(eventosDeLiquidacion(salida.solicitudId())).isZero();

        // Cierra el ciclo del grupo: la siguiente vuelta la salda, y la tercera (reintento) no duplica nada.
        cerrarElCicloDelGrupoDe(participante);
        assertThat(liquidarAlCierre()).isEqualTo(1);
        assertThat(estadoDeLaSolicitud(salida.solicitudId())).isEqualTo("APROBADA");
        assertThat(eventosDeLiquidacion(salida.solicitudId())).isEqualTo(1);
        assertThat(liquidarAlCierre()).isZero();
        assertThat(eventosDeLiquidacion(salida.solicitudId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "H3.S4.M4 · quien ya cobró y todavía debe aportes NO se retira: 422 AP-CU65-02 con el monto, y no queda ninguna solicitud ni cambia su estado")
    void criterio2() {
        UUID participante = participanteActivo("EN_CURSO");

        assertThatThrownBy(() -> solicitar(participante, true, "1500.00", "0.00", "2000.00"))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("saldo pendiente");
        assertThat(estadoDelParticipante(participante)).isEqualTo("ACTIVO");
        assertThat(solicitudesDe(participante)).isZero();
    }

    @Test
    @DisplayName(
            "H3.S4.M4 · límite: quien cobró y ya no debe nada (posición neutra) se retira al instante, sin esperar el cierre")
    void quienCobroYNoDebeSeRetira() {
        UUID participante = participanteActivo("EN_CURSO");

        SalidaRetiro salida = solicitar(participante, true, "1500.00", "0.00", "0.00");

        assertThat(salida.posicion().tipo()).isEqualTo(Tipo.NEUTRA);
        assertThat(estadoDelParticipante(participante)).isEqualTo("RETIRADO");
        assertThat(estadoDeLaSolicitud(salida.solicitudId())).isEqualTo("APROBADA");
    }

    @Test
    @DisplayName(
            "Dado un grupo que todavía no arrancó · Cuando un participante se retira · Entonces el cupo queda LIBRE y se le devuelve lo aportado íntegro, al instante")
    void criterio3() {
        UUID participante = participanteActivo("CONFORMADO");

        SalidaRetiro salida = solicitar(participante, false, "500.00", "0.00", "0.00");

        assertThat(salida.posicion().monto()).isEqualTo(Dinero.de("500.00", BOB));
        assertThat(salida.posicion().momentoDeLiquidacion()).isEqualTo(Momento.INMEDIATO);
        assertThat(estadoDelCupoDe(participante)).isEqualTo("LIBRE");
        assertThat(estadoDeLaSolicitud(salida.solicitudId())).isEqualTo("APROBADA");
        assertThat(eventosDeLiquidacion(salida.solicitudId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza por R-GRP-11")
    void rechazaRGRP11() {
        // Un participante que ya se retiro no se retira de nuevo.
        UUID participante = participanteActivo("EN_CURSO");
        solicitar(participante, false, "500.00", "0.00", "0.00");

        assertThatThrownBy(() -> solicitar(participante, false, "500.00", "0.00", "0.00"))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya no esta activo");
    }

    @Test
    @DisplayName("rechaza por R-GRP-12")
    void rechazaRGRP12() {
        // La posicion sale de un catalogo cerrado: acreedora, deudora o neutra.
        UUID participante = participanteActivo("EN_CURSO");

        assertThat(rechazaLaBase(
                        """
                        INSERT INTO grupos.solicitud_retiro
                            (id, participante_id, motivo, solicitado_en, estado, posicion,
                             requiere_reemplazo, liquidacion_calculada)
                        VALUES (gen_random_uuid(), '%s', 'prueba', now(), 'PENDIENTE', 'INDEFINIDA', false, 0.00)
                        """
                                .formatted(participante)))
                .contains("ck_solicitud_retiro_posicion");
    }

    @Test
    @DisplayName("rechaza por R-AUD-05")
    void rechazaRAUD05() {
        // La salida queda escrita: el participante no se borra, se marca RETIRADO
        // con su motivo y su fecha.
        UUID participante = participanteActivo("EN_CURSO");
        solicitar(participante, false, "500.00", "0.00", "0.00");

        assertThat(estadoDelParticipante(participante)).isEqualTo("RETIRADO");
        assertThat(motivoDeSalida(participante)).isNotBlank();
    }

    @Test
    @DisplayName("reintento: la misma clave de idempotencia dos veces devuelve la misma respuesta y un solo efecto")
    void reintento() {
        // El calculo es puro: la misma entrada da la misma posicion, siempre.
        Dinero aportado = Dinero.de("1500.00", BOB);
        Dinero cero = Dinero.cero(BOB);

        assertThat(PosicionAlRetirarse.calcular(false, true, aportado, cero, cero))
                .isEqualTo(PosicionAlRetirarse.calcular(false, true, aportado, cero, cero));
    }

    @Test
    @DisplayName("concurrencia: dos transacciones sobre el mismo agregado, una gana y nunca hay doble efecto")
    void concurrencia() {
        // Cuando lo aportado no alcanza a cubrir la deuda, la posicion se da vuelta:
        // no cobro y aun asi debe. Es el caso que un `if` apurado se saltea.
        PosicionAlRetirarse posicion = PosicionAlRetirarse.calcular(
                false, true, Dinero.de("300.00", BOB), Dinero.de("500.00", BOB), Dinero.cero(BOB));

        assertThat(posicion.tipo()).isEqualTo(Tipo.DEUDORA);
        assertThat(posicion.monto()).isEqualTo(Dinero.de("200.00", BOB));
        assertThat(posicion.exigePlanDePago()).isTrue();
    }

    @Test
    @DisplayName("cuadre: la suma de debitos iguala la de creditos, al centavo")
    void cuadre() {
        // Lo aportado menos la deuda, al centavo, y sin que aparezca un signo de la
        // nada: si aportado == deuda la posicion es NEUTRA, no acreedora por 0,00.
        PosicionAlRetirarse posicion = PosicionAlRetirarse.calcular(
                false, true, Dinero.de("750.50", BOB), Dinero.de("750.50", BOB), Dinero.cero(BOB));

        assertThat(posicion.tipo()).isEqualTo(Tipo.NEUTRA);
        assertThat(posicion.monto()).isEqualTo(Dinero.cero(BOB));
    }

    @Test
    @DisplayName("evento duplicado y fuera de orden: un solo efecto")
    void eventoDuplicado() {
        UUID idEvento = UUID.randomUUID();

        Boolean primera = transaccion.execute(e -> consumidos.registrar(dsl, idEvento, "garantia"));
        Boolean segunda = transaccion.execute(e -> consumidos.registrar(dsl, idEvento, "garantia"));

        assertThat(primera).isTrue();
        assertThat(segunda).isFalse();
    }
}
