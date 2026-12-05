package bo.aportaya.cumplimiento.cribados.aplicacion;

import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** CU-143 · un cribado con su resultado, para publicidad o para el oficial de cumplimiento. Sin el motivo. */
@Service
public class CU143ConsultarCribado {

    private final Datos datos;
    private final CribadosRepositorio cribados;

    public CU143ConsultarCribado(Datos datos, CribadosRepositorio cribados) {
        this.datos = datos;
        this.cribados = cribados;
    }

    @Transactional(readOnly = true)
    public Optional<FichaDeCribado> ejecutar(UUID cribadoId, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> cribados.porId(dsl, cribadoId));
    }
}
