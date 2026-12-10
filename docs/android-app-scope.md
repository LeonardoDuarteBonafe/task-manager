# TaskManager para Android — escopo e evolução

**Estado do documento:** 29/11/2026  
**Versão Android analisada:** 0.2.0  
**Foco atual:** uso pessoal diário em Android, inclusive sem internet

## Objetivo

O TaskManager ajuda a lembrar e tratar pendências que acontecem uma vez ou se repetem. Seu fluxo principal é: definir uma tarefa e seu horário, receber um aviso, concluir ou ignorar aquela ocorrência e continuar recebendo lembretes das ocorrências que ainda estiverem pendentes.

A versão Android foi criada para que esse fluxo dependa do próprio telefone. Ela guarda os dados em SQLite e agenda alarmes locais pelo Android. A versão web/PWA permanece no repositório, mas não é necessária para usar o app Android e ainda não compartilha dados com ele.

## Como o app funciona hoje

Uma **tarefa** contém o título, notas, horário, regra de recorrência, intervalo entre lembretes, aviso prévio e perfil de som. Uma **ocorrência** representa uma execução dessa tarefa em uma data e hora específicas. Tratar uma ocorrência não encerra a tarefa recorrente; encerrar a tarefa cancela seus próximos avisos.

```text
Tarefa configurada
    │
    ├── aviso prévio opcional ──► "Em 30 min: ..."
    │
    └── horário previsto ───────► ocorrência pendente
                                    │
                                    ├── lembrete repetido no intervalo escolhido
                                    ├── concluir ──► para os lembretes dessa ocorrência
                                    └── ignorar ───► para os lembretes dessa ocorrência
```

O app agenda a próxima data de cada tarefa e os lembretes das ocorrências pendentes. Ao reiniciar o aparelho ou mudar o fuso horário, tenta reconstruir os agendamentos a partir do banco local. Sem permissão para alarmes exatos, usa alarmes aproximados; sem permissão de notificações, não consegue exibir os avisos.

## Funcionalidades implementadas

| Área | Comportamento atual |
| --- | --- |
| Tarefas | Criar, editar e encerrar tarefas com título, notas, data inicial, data final opcional e horário. |
| Recorrência | Uma vez, diariamente, semanalmente em dias escolhidos ou mensalmente. Uma tarefa para o dia 31 não ocorre em meses sem dia 31. |
| Pendências | Mostrar ocorrências vencidas, concluir ou ignorar no app ou pela própria notificação. |
| Lembretes | Repetir o aviso principal enquanto a ocorrência continuar pendente, no intervalo configurado de 1 a 1.440 minutos. |
| Aviso prévio | Desligado ou 5, 15, 30 ou 60 minutos antes da próxima ocorrência; usa o som padrão de notificação. |
| Som principal | Sem som, som padrão de notificação, som padrão de alarme do aparelho ou toque escolhido no seletor do Android. |
| Tela inicial | Próxima tarefa em destaque, seguida por pendências vencidas e próximas tarefas. |
| Uso offline | Dados e agendamento no aparelho, sem login ou permissão de internet. |
| Manutenção | Reagendamento após reinício do Android, mudança de hora/fuso e concessão da permissão de alarmes exatos. |

**O perfil “som de alarme” usa o toque padrão de alarme em uma notificação.** Ele ainda não abre uma tela de despertador nem mantém o som tocando continuamente até uma ação do usuário.

## Estrutura técnica

| Componente | Responsabilidade |
| --- | --- |
| `android/app/src/main/java/com/taskmanager/android/MainActivity.java` | Interface, formulário de tarefas e ações do usuário. |
| `TaskDatabase.java` | Banco SQLite local, tarefas, ocorrências e migração do esquema. |
| `Recurrence.java` | Cálculo da próxima data conforme a regra da tarefa. |
| `ReminderEngine.java` | Criação e cancelamento de alarmes, avisos prévios, notificações e tratamento de ocorrências. |
| `AlarmReceiver.java` e `SystemReceiver.java` | Recebimento dos alarmes e eventos do sistema, como reinício e mudança de fuso. |
| `android/build-local.ps1` | Execução dos testes e geração do APK neste computador. |
| `.github/workflows/android.yml` | Compilação e publicação do APK de depuração como artefato do workflow. |

O projeto usa Java 17, Android SDK 35, Gradle 8.11.1 e suporta Android 8.0 ou superior (`minSdk 26`). O APK de depuração fica em `android/app/build/outputs/apk/debug/app-debug.apk` após a compilação.

## Estado de validação

- O código compila, o APK de depuração foi gerado e sua assinatura foi verificada.
- Os quatro testes unitários existentes cobrem regras de recorrência diária, semanal, mensal e data final.
- Ainda não houve teste de instalação ou de notificações em um Android real: nenhum aparelho estava conectado ao ADB durante a validação.
- A migração do banco da versão 1 para a versão 2 está implementada, mas ainda precisa ser exercitada em um aparelho com tarefas já cadastradas.

Esses resultados confirmam a compilação e as regras testadas. Eles ainda não comprovam a entrega pontual de avisos quando o telefone está bloqueado, em economia de bateria ou após um reinício.

## Limites atuais

- Os dados ficam apenas neste aparelho. Não há backup, exportação, importação nem sincronização com o desktop ou com o PWA.
- Desinstalar o app ou limpar seus dados remove as tarefas locais.
- O banco guarda se cada ocorrência foi concluída ou ignorada e quando isso aconteceu, mas não há uma tela de histórico, uma trilha completa de ações ou relatórios.
- Não há opção de adiar uma ocorrência, reagendar uma ocorrência isolada ou configurar vários avisos prévios para a mesma tarefa.
- A escolha de um toque depende dos sons e do seletor disponíveis no Android do usuário.
- Os canais de notificação também podem ser alterados ou silenciados nas configurações do sistema. Depois que um canal é criado, o app não pode mudar seu comportamento sonoro programaticamente; por isso usa canais distintos para os perfis de som.
- A interface atual é funcional e simples. Ainda faltam refinamento visual, acessibilidade e testes de interação em diferentes tamanhos de tela.

## Opções de melhoria

| Prioridade sugerida | Melhoria | Benefício | Complexidade relativa |
| --- | --- | --- | --- |
| 1 | Testar em aparelho real: avisos prévios, repetição, ações da notificação, tela bloqueada, reinício e economia de bateria. | Descobrir falhas antes de depender do app todos os dias. | Média |
| 1 | Exportar e importar tarefas e ocorrências em arquivo local. | Evitar perda de dados ao trocar ou reinstalar o telefone. | Média |
| 1 | Mostrar no app o estado das permissões e o horário do próximo alarme efetivamente agendado. | Dar confiança de que os lembretes estão prontos. | Média |
| 2 | Melhorar a interface: navegação, formulário, estados vazios, contraste, ícones e visualização da agenda. | Tornar o uso diário mais rápido e claro. | Média |
| 2 | Adiar uma ocorrência por alguns minutos e configurar vários avisos prévios. | Oferecer mais controle sem perder a pendência. | Média |
| 2 | Criar uma tela de histórico, com ocorrências concluídas e ignoradas. | Acompanhar o que foi feito. | Média |
| 3 | Modo despertador com tela própria e som contínuo até concluir ou adiar. | Aviso mais forte para tarefas críticas. | Alta |
| 3 | Sincronizar Android e desktop, com resolução de conflitos offline. | Acessar e editar as mesmas tarefas nos dois dispositivos. | Alta |
| 3 | Widget ou indicador persistente da próxima tarefa. | Consultar o próximo compromisso sem abrir o app. | Média/alta |

As prioridades são uma proposta para transformar o app em ferramenta de uso diário; não representam funcionalidades já prometidas ou implementadas.

## Complexidades e desafios

### Confiabilidade dos horários

O Android controla o consumo de bateria e pode atrasar alarmes aproximados. Alarmes exatos exigem uma permissão específica nas versões recentes. O app precisa reagendar avisos após reinício e mudanças de hora ou fuso, e testar o comportamento em fabricantes e modos de economia de bateria diferentes. A [documentação oficial de alarmes](https://developer.android.com/develop/background-work/services/alarms) descreve essas restrições.

### Permissões e sons

Em versões recentes do Android, o usuário precisa permitir notificações. Além disso, as configurações dos canais de notificação feitas no sistema prevalecem sobre as escolhas iniciais do app. Testes precisam cobrir permissão negada, concedida depois, canal silenciado e toque personalizado indisponível. Referências: [permissão de notificações](https://developer.android.com/develop/ui/compose/notifications/notification-permission) e [canais de notificação](https://developer.android.com/develop/ui/compose/notifications/channels).

### Recorrência e estado offline

Datas mensais, mudança de fuso, horários passados e várias ocorrências pendentes exigem regras consistentes. O agendador precisa evitar avisos duplicados, manter os lembretes de cada ocorrência separados e cancelar apenas o que foi tratado. Uma futura sincronização acrescentará conflitos entre alterações feitas offline no telefone e no desktop.

### Proteção dos dados pessoais

O banco local simplifica o uso offline, mas cria dependência do aparelho. Backup e restauração devem preservar tarefas, ocorrências e configurações sem reativar avisos já concluídos. Até existir um mecanismo testado de exportação ou sincronização, perda ou troca do aparelho pode significar perda dos dados.

## Próximo marco recomendado

Instalar o APK atual em um Android real e executar uma rotina curta de validação: criar tarefas únicas e recorrentes, testar aviso prévio e cada perfil de som, fechar o app, bloquear a tela, reiniciar o aparelho e confirmar que concluir ou ignorar interrompe os lembretes. Em seguida, implementar exportação/importação antes de usar o banco local como único registro de tarefas importantes.
