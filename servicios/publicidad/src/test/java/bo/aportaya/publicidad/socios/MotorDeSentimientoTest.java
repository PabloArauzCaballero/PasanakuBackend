package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.dominio.MotorDeSentimiento;
import bo.aportaya.publicidad.socios.dominio.MotorDeSentimiento.Polaridad;
import bo.aportaya.publicidad.socios.dominio.MotorDeSentimiento.Termino;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S7.M1 · el sentimiento por reglas (D3) en sus tres niveles: correcto (terminos de la semilla 28 con su peso),
 * limite (negacion dentro y fuera de la clausula, frase antes que palabra, acentos y mayusculas, sin texto por
 * estrellas) e invalido (texto sin terminos → NEUTRA, nulo, solo puntuacion). Los terminos son los de
 * {@code infra/seeders/minimos/28-terminos-sentimiento.json}.
 */
class MotorDeSentimientoTest {

    static final MotorDeSentimiento MOTOR = new MotorDeSentimiento(List.of(
            new Termino("excelente", "POSITIVA", 3),
            new Termino("bueno", "POSITIVA", 1),
            new Termino("rapido", "POSITIVA", 1),
            new Termino("tarde", "NEGATIVA", 1),
            new Termino("malo", "NEGATIVA", 2),
            new Termino("nunca llego", "NEGATIVA", 3)));

    @Test
    @DisplayName("correcto: «no me gustó, llegó tarde» es negativa; «Excelente y rápido» es positiva con sus menciones")
    void correcto() {
        assertThat(MOTOR.clasificar("no me gustó, llegó tarde", 4).polaridad()).isEqualTo(Polaridad.NEGATIVA);
        var r = MOTOR.clasificar("Excelente y rápido", 1);
        assertThat(r.polaridad()).isEqualTo(Polaridad.POSITIVA);
        assertThat(r.puntaje()).isEqualTo(4);
        assertThat(r.menciones())
                .extracting(MotorDeSentimiento.Mencion::termino)
                .containsExactly("excelente", "rapido");
    }

    @Test
    @DisplayName(
            "límite: «no es malo» es positiva; «nunca llegó» es la frase negativa, no una negación; sin texto decide por estrellas")
    void limites() {
        assertThat(MOTOR.clasificar("no es malo", 1).polaridad()).isEqualTo(Polaridad.POSITIVA);
        assertThat(MOTOR.clasificar("NUNCA LLEGÓ el pedido", 5).polaridad()).isEqualTo(Polaridad.NEGATIVA);
        assertThat(MOTOR.clasificar("no, estuvo bueno", 1).polaridad()).isEqualTo(Polaridad.POSITIVA);
        assertThat(MOTOR.clasificar("bueno pero tarde", 1).polaridad()).isEqualTo(Polaridad.NEUTRA);
        assertThat(MOTOR.clasificar(null, 5).polaridad()).isEqualTo(Polaridad.POSITIVA);
        assertThat(MOTOR.clasificar("  ", 3).polaridad()).isEqualTo(Polaridad.NEUTRA);
        assertThat(MOTOR.clasificar("", 2).polaridad()).isEqualTo(Polaridad.NEGATIVA);
    }

    @Test
    @DisplayName("inválido: un texto sin términos o solo puntuación es NEUTRA aunque las estrellas sean extremas")
    void sinTerminos() {
        assertThat(MOTOR.clasificar("lo compré para mi mamá", 1).polaridad()).isEqualTo(Polaridad.NEUTRA);
        assertThat(MOTOR.clasificar("?!...", 5).polaridad()).isEqualTo(Polaridad.NEUTRA);
        assertThat(MotorDeSentimiento.normalizar("Ñandú RÁPIDO")).isEqualTo("nandu rapido");
    }
}
