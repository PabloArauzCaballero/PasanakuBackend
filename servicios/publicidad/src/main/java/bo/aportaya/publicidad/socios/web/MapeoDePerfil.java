package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.dominio.PerfilDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaPerfilDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PerfilDelPortal;
import java.net.URI;

/** CU-146 · del perfil al contrato y de la entrada (lista blanca) a los cambios. */
public final class MapeoDePerfil {

    private MapeoDePerfil() {}

    public static PerfilDelPortal perfil(PerfilDelSocio p) {
        return new PerfilDelPortal(
                        p.socioId(),
                        p.razonSocial(),
                        p.nit(),
                        PerfilDelPortal.EstadoEnum.fromValue(p.estado()),
                        PerfilDelSocio.PROTEGIDOS.stream()
                                .map(PerfilDelPortal.CamposProtegidosEnum::fromValue)
                                .toList())
                .matriculaSeprec(p.matriculaSeprec())
                .domicilioLegal(p.domicilioLegal())
                .representanteLegal(p.conRepresentante() ? MapeoDeExpedientes.NOMBRE_NO_DISPONIBLE : null)
                .logoUrl(p.logoUrl() == null ? null : URI.create(p.logoUrl()))
                .descripcion(p.descripcion())
                .rubro(p.rubro())
                .categoriaPrincipal(p.categoriaPrincipal())
                .emailContacto(p.emailContacto())
                .telefonoContacto(p.telefonoContacto());
    }

    public static PerfilDelSocio.Cambios cambios(EntradaPerfilDelSocio e) {
        return new PerfilDelSocio.Cambios(
                e.getLogoUrl() == null ? null : e.getLogoUrl().toString(),
                e.getDescripcion(),
                e.getRubro(),
                e.getCategoriaPrincipal(),
                e.getEmailContacto(),
                e.getTelefonoContacto());
    }
}
