package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.DiasQueQuedaban;
import bo.aportaya.garantia.infraestructura.AccesosDePersonas;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Cuantos dias habiles le tocan a la persona desde el proximo aviso: el plazo entero, o los que le quedaban si solo estuvo
 * suspendida (R-GAR-22). Lo usan quien publica el aviso y quien anota la constancia, para que digan lo mismo.
 */
final class DiasParaResponder {

    private final AccesosDePersonas accesos = new AccesosDePersonas();
    private final CalendarioHabil calendario;
    private final int descargo;
    private final int apelacion;

    DiasParaResponder(CalendarioHabil calendario, int descargo, int apelacion) {
        this.calendario = calendario;
        this.descargo = descargo;
        this.apelacion = apelacion;
    }

    int de(DSLContext dsl, UUID expedienteId, Tipo tipo) {
        int entero = tipo == Tipo.DESCARGO_HABILITADO ? descargo : apelacion;
        return accesos.pausa(dsl, expedienteId, tipo)
                .map(p -> DiasQueQuedaban.de(p.desde(), p.limite(), entero, calendario))
                .orElse(entero);
    }
}
