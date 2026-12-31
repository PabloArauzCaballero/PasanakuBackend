package bo.aportaya.plataforma.pruebas.web;

import bo.aportaya.plataforma.mensajeria.EnviosFallidos;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** La consulta de envios fallidos sobre la conexion que se le de: para probarla con el rol real de cada servicio. */
public final class EnviosFallidosDePrueba {

    private EnviosFallidosDePrueba() {}

    public static EnviosFallidos sobre(String esquema, DataSource fuente) {
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("dsl", DSL.using(fuente, SQLDialect.POSTGRES));
        return new EnviosFallidos(esquema, fabrica.getBeanProvider(DSLContext.class));
    }
}
