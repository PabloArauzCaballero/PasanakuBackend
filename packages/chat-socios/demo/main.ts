import { bootstrapApplication } from '@angular/platform-browser'
import { ChangeDetectionStrategy, Component } from '@angular/core'
import { BandejaDelSocioComponent } from '../src/bandeja-del-socio/bandeja-del-socio'
import type { Escenario, Falla } from '../src/doble/backend-doble'
import { proveerDoble } from '../src/doble/proveer-doble'

/**
 * PÁGINA DE PRUEBA del paquete: monta el contenedor real contra el DOBLE declarado de L1/L2
 * (regla 65) con datos sintéticos. No es el portal: sirve para mirar los estados y tomar las
 * capturas (regla 95.7). Parámetros: `?escenario=correcto|vacia|tope|ventas|caida`,
 * `&tema=light|dark`, `&falla=leerMensajes|enviar|preferencias`.
 */
const parametros = new URLSearchParams(location.search)
const ESCENARIOS: readonly Escenario[] = ['correcto', 'vacia', 'tope', 'ventas', 'caida']
const FALLAS: readonly Falla[] = ['leerMensajes', 'enviar', 'preferencias']
const escenario = ESCENARIOS.find((e) => e === parametros.get('escenario')) ?? 'correcto'
const tema = parametros.get('tema') === 'dark' ? 'dark' : 'light'
document.documentElement.setAttribute('data-theme', tema)

const doble = proveerDoble(escenario, { responderListo: true, abrirSolo: true })
for (const f of FALLAS) if (parametros.getAll('falla').includes(f)) doble.backend.fallas.add(f)

@Component({
  selector: 'app-demo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BandejaDelSocioComponent],
  template: `<main class="marco"><ap-chat-bandeja-del-socio /></main>`,
  styles: `
    :host { display: block; }
    .marco { box-sizing: border-box; height: 100dvh; padding: var(--s4); display: flex; flex-direction: column; }
    ap-chat-bandeja-del-socio { flex: 1; min-height: 0; }
    @media (max-width: 40rem) { .marco { padding: var(--s3) var(--s2); } }
  `,
})
class Demo {}

void bootstrapApplication(Demo, { providers: doble.proveedores })
