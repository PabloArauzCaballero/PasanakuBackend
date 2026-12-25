package bo.aportaya.garantia.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * El saldo y los dias de mora de una obligacion, segun su dueno ({@code aportes}, regla 98.1.1): el cliente que declara un
 * incumplimiento ya no los afirma (dec9 lote5, H3.S1.M1). Se pregunta FUERA de la transaccion (regla 96.3.4).
 *
 * <p>Regla del consumidor: lo que no sea un 200 entendible o un 404 es {@link Resultado#sinRespuesta()} y quien declara
 * falla cerrado (503) sin abrir el expediente. "No pude saber el saldo" jamas se lee como "el saldo es cero".
 */
@FunctionalInterface
public interface ObligacionesEnMora {

    record Lectura(
            UUID obligacionId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            Dinero saldoPendiente,
            int diasMora,
            LocalDate finDeGracia) {

        /** El ultimo dia de gracia todavia se puede pagar: recien al siguiente la cuota esta atrasada. */
        public boolean terminoLaGracia(LocalDate hoy) {
            return hoy.isAfter(finDeGracia);
        }

        /**
         * La unica regla para señalar a alguien por una cuota (CU-25, precondicion 1), por la ruta y por el aviso
         * automatico. {@code diasMora} no sirve para decidirlo: aportes no lo actualiza cuando la cuota pasa a mora, y en
         * una vencida de verdad es 0.
         */
        public boolean estaEnMora(LocalDate hoy) {
            return !saldoPendiente.esCero() && terminoLaGracia(hoy);
        }
    }

    /** Una lectura, la certeza de que la obligacion no existe, o la falta de respuesta del dueno. */
    record Resultado(Optional<Lectura> lectura, boolean inexistente) {
        public static Resultado de(Lectura lectura) {
            return new Resultado(Optional.of(lectura), false);
        }

        public static Resultado noExiste() {
            return new Resultado(Optional.empty(), true);
        }

        public static Resultado sinRespuesta() {
            return new Resultado(Optional.empty(), false);
        }
    }

    Resultado de(UUID obligacionId);
}
