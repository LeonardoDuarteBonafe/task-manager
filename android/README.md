# Dia a Dia para Android

Versão Android nativa e independente do servidor web. Tarefas, ocorrências e estado dos lembretes ficam em um banco SQLite privado no aparelho. Não há login nem permissão de internet nesta versão.

## O que já faz

- Criar e editar tarefas únicas, diárias, semanais e mensais, com horário, notas, data final opcional e intervalo de repetição do aviso.
- Exibir pendências vencidas antes das próximas tarefas.
- Concluir ou ignorar uma ocorrência no app ou pela notificação; encerrar uma tarefa inteira.
- Concluir antecipadamente a próxima ocorrência na tela inicial, na lista de tarefas ou na agenda. Ela fica no histórico e as próximas datas da recorrência continuam agendadas.
- Agendar alarmes locais que continuam com o app fechado e restaurá-los após reiniciar o Android.
- Solicitar permissão de notificações e orientar a concessão de alarmes exatos. Sem a segunda permissão, usa alarmes aproximados.
- Configurar por tarefa um aviso prévio desligado ou 5, 15, 30 ou 60 minutos antes do horário.
- Escolher por tarefa entre som padrão de notificação, som padrão de alarme do aparelho, toque do sistema escolhido ou aviso sem som. O aviso prévio usa o som padrão de notificação.
- Ver a próxima tarefa em destaque na tela inicial.
- Consultar a agenda mensal, filtrar as ocorrências por situação e ver o resumo de cada dia. As finalizadas incluem concluídas e ignoradas; as pendentes incluem previsões futuras.
- Concluir ou ignorar pendências e editar tarefas pela agenda. As previsões usam a programação atual e podem mudar quando uma tarefa é editada ou encerrada.
- Navegar entre início, tarefas, agenda e ajustes, com estados vazios e indicação de permissões de lembretes.
- Cadastrar tarefas com campos organizados em seções; os dias da semana e a escolha de toque aparecem quando aplicáveis.

Uma recorrência mensal marcada para o dia 31 pula os meses que não possuem dia 31. O fuso horário segue o configurado no Android.

## Abrir e instalar

O APK de depuração já gerado está em `app/build/outputs/apk/debug/app-debug.apk`. Copie esse arquivo para o Android, abra-o pelo gerenciador de arquivos e autorize a instalação de apps dessa origem quando o sistema solicitar.

Para gerar outro APK neste computador, abra o PowerShell na pasta `android/` e execute `./build-local.ps1`. O script roda os testes de recorrência e compila o APK com as ferramentas portáteis instaladas em `.toolchain/`. Também é possível abrir `android/` no Android Studio com JDK 17 e Android SDK 35 e usar **Build > Build APK(s)**. O projeto inclui Gradle Wrapper 8.11.1.

O workflow `.github/workflows/android.yml` também executa os testes e disponibiliza um APK de depuração como artefato quando as alterações Android forem enviadas ao GitHub. Esse APK é destinado à instalação e teste pessoal, sem assinatura de distribuição.

No primeiro uso, permita notificações. Para avisos próximos do horário escolhido, conceda também **Alarmes e lembretes** quando o app oferecer o atalho às configurações.

O perfil **som de alarme** toca o som padrão de alarme como notificação. Ele não abre uma tela de despertador nem mantém o som tocando continuamente. O Android permite alterar ou silenciar os canais de notificação nas configurações do app; essas escolhas do sistema prevalecem sobre as configurações internas.

## Limites desta primeira versão

- Os dados ficam somente neste aparelho; ainda não há sincronização com o PWA ou desktop, nem importação dos dados da versão web.
- O Android pode atrasar avisos se a permissão de alarmes exatos for negada, ou impedir notificações se elas forem bloqueadas.
- Desinstalar ou limpar os dados do app remove as tarefas locais. Exportação e backup ainda não estão implementados.
- A compilação e os testes unitários de recorrência e da agenda passaram neste computador. A interface da agenda, a navegação com teclado e texto ampliado e o funcionamento de alarmes e notificações com o app fechado ainda precisam ser validados em um aparelho Android real.

## Referência de design

As telas geradas no Sleek e o direcionamento estão em `../docs/sleek/` e `../docs/android-design-brief.md`. A implementação adapta os exemplos ao estado real do app: não há backup nem garantia de entrega pontual dos avisos. As fontes Atkinson Hyperlegible e os ícones Phosphor estão incluídos localmente para funcionamento offline; suas licenças estão em `app/src/main/assets/fonts/`.
