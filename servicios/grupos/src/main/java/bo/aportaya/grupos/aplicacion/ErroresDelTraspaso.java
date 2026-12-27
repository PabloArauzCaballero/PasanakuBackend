package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.TraspasoAdmisible.Motivo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/** Los rechazos de CU-64, con el codigo que el contrato publica. */
final class ErroresDelTraspaso {

    private ErroresDelTraspaso() {}

    static ErrorDeNegocio de(Motivo motivo) {
        return new ErrorDeNegocio(CodigoError.de(64, motivo.numero()), motivo.mensaje());
    }

    /**
     * Otro traspaso gano la carrera, o el cupo cambio de titular desde que se voto el acuerdo. Quien dijo ser titular
     * ya no lo es: AP-CU64-06; sin titular que comprobar (CU-66): AP-CU64-01.
     */
    static ErrorDeNegocio cupoCambioDeTitular(CU64TraspasarCupo.EntradaTraspaso entrada) {
        return de(entrada.titularQueLlama().isPresent() ? Motivo.NO_ES_TITULAR : Motivo.CUPO_NO_TRASPASABLE);
    }
}
