package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte.Resultado;
import bo.aportaya.tarifas.infraestructura.TarifarioRepositorio;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 155 · los impuestos de un importe en una fecha, para quien factura algo que no es una comision (publicidad, el ERP).
 * La fecha es la del hecho que se factura (en una comision, la de la comision). Una nota de credito no se calcula aca: su IVA es
 * proporcional al de la factura que corrige.
 */
@Service
public class ConsultarImpuestos {

    private final Datos datos;
    private final TarifarioRepositorio tarifarios;

    public ConsultarImpuestos(Datos datos, TarifarioRepositorio tarifarios) {
        this.datos = datos;
        this.tarifarios = tarifarios;
    }

    /** @param incluidos si el importe ya los contiene; si no, es el neto y se le suman. */
    @Transactional(readOnly = true)
    public Resultado de(Dinero importe, boolean incluidos, LocalDate fecha, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var vigentes = tarifarios.impuestosVigentes(dsl, fecha);
            // Falta el IVA aunque haya otros: no se contesta una cuenta sin el.
            if (vigentes.stream().noneMatch(i -> "IVA".equals(i.codigo()))) {
                // Sin catalogo para esa fecha no se contesta «cero impuestos».
                throw new ErrorDeNegocio(CodigoError.de(32, 6), "No hay IVA cargado para esa fecha.");
            }
            return incluidos
                    ? ImpuestosDelImporte.contenidosEn(importe, vigentes)
                    : ImpuestosDelImporte.sumadosA(importe, vigentes);
        });
    }
}
