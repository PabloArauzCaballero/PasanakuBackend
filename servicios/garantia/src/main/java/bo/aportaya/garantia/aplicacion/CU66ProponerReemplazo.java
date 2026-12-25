package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante.EntradaReemplazo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante.SalidaReemplazo;
import bo.aportaya.garantia.dominio.puertos.CandidatosDelGrupo;
import bo.aportaya.garantia.dominio.puertos.CandidatosDelGrupo.Candidato;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * CU-66 · proponer un reemplazo sabiendo quien entra. Le pregunta a {@code grupos} ANTES de abrir la transaccion: sin saber de
 * quien es el participante no se puede asegurar que nadie decida lo suyo, asi que si {@code grupos} no contesta no se propone.
 */
@Service
public class CU66ProponerReemplazo {

    private static final int REINTENTAR_EN_SEGUNDOS = 30;

    private final CU66ReemplazarParticipante reemplazo;
    private final CandidatosDelGrupo candidatos;

    public CU66ProponerReemplazo(CU66ReemplazarParticipante reemplazo, CandidatosDelGrupo candidatos) {
        this.reemplazo = reemplazo;
        this.candidatos = candidatos;
    }

    public SalidaReemplazo proponer(EntradaReemplazo entrada, ContextoSesion ctx) {
        if (entrada.entranteId() == null) {
            return reemplazo.proponer(entrada, Optional.empty(), ctx);
        }
        Optional<Candidato> candidato;
        try {
            candidato = candidatos.candidato(entrada.entranteId());
        } catch (RuntimeException noContesto) {
            throw new ServicioNoDisponible(
                    CodigoError.de(66, 6),
                    "No pudimos confirmar quien es la persona que entra: no se propuso nada. Reintenta en unos segundos.",
                    REINTENTAR_EN_SEGUNDOS);
        }
        if (candidato.isEmpty()) {
            throw new ErrorDeNegocio(CodigoError.de(66, 3), "Esa persona no existe en el grupo: elegi a otra.");
        }
        return reemplazo.proponer(entrada, candidato, ctx);
    }
}
