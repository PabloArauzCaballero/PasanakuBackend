import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core'
import { BandejaDelSocioComponent } from '@aportaya/chat-socios/bandeja-del-socio/bandeja-del-socio'
import { SOCIO_DEL_PORTAL } from '@aportaya/chat-socios/dominio/puertos'
import { SocioActivo } from '../../nucleo/socio-activo'

/** La bandeja de UN negocio: `SOCIO_DEL_PORTAL` se fija al crear este componente y vale mientras vive. */
@Component({
  selector: 'ap-chats-de-un-negocio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [{ provide: SOCIO_DEL_PORTAL, useFactory: () => inject(SocioActivo).elegidoId() ?? '' }],
  imports: [BandejaDelSocioComponent],
  template: `<ap-chat-bandeja-del-socio />`,
})
export class ChatsDeUnNegocio {}

/**
 * CU-155 · los chats del negocio, con el paquete `chat-socios`. Al cambiar de negocio en la cabecera la bandeja se crea
 * de nuevo (`track`): si no, la persona seguiría respondiendo en nombre del negocio anterior.
 */
@Component({
  selector: 'ap-vista-de-chats',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChatsDeUnNegocio],
  template: `@for (id of negocio(); track id) { <ap-chats-de-un-negocio /> }`,
  styles: `:host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }`,
})
export class VistaDeChats {
  private readonly socio = inject(SocioActivo)
  protected readonly negocio = computed(() => [this.socio.elegidoId()].filter((id): id is string => !!id))
}
