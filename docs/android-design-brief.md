# TaskManager Android — direcionamento de interface

Este documento prepara a evolução da interface a partir de `android-app-scope.md` e da prioridade informada: facilidade de uso no dia a dia. Ele distingue o comportamento existente de possibilidades futuras; não é uma descrição de funcionalidades já entregues.

## Objetivo

Permitir que uma pessoa identifique rapidamente o que precisa de atenção, trate uma ocorrência e cadastre ou edite tarefas recorrentes com confiança. O aplicativo continua nativo para Android, de uso pessoal e offline, com dados no aparelho.

## Fluxos para o design

- **Início:** destacar a próxima tarefa, as ocorrências pendentes e as próximas tarefas. Deixar visíveis os estados vazios e o acesso para criar uma tarefa.
- **Pendência:** apresentar título, horário previsto e notas, com ações claras para concluir ou ignorar apenas aquela ocorrência.
- **Tarefas:** encontrar e editar uma tarefa, entender sua recorrência e encerrar a série mediante confirmação.
- **Criar e editar:** organizar nome, notas, data, horário e recorrência antes das opções de lembrete; revelar dias da semana e escolha de toque quando forem relevantes. Preservar todos os controles e regras existentes.
- **Avisos:** explicar quando falta permissão de notificações ou alarmes exatos, oferecendo acesso às configurações do Android sem prometer pontualidade que o sistema não garante.

## Direção visual e usabilidade

Uma interface acolhedora, tranquila e objetiva, com cores de fundo suaves, azul para ações principais e sinais de atenção distintos para pendências. Tipografia legível, hierarquia clara, espaços generosos, cantos moderadamente arredondados e ícones acessíveis devem apoiar a navegação sem depender apenas de cor. Os controles devem funcionar em telas pequenas, com textos ampliados, teclado aberto e áreas de toque confortáveis. O conteúdo e as ações precisam refletir dados reais e permanecer utilizáveis sem conexão.

## Regras que o design deve preservar

- Concluir ou ignorar afeta uma ocorrência; encerrar afeta a tarefa e seus próximos avisos.
- A recorrência pode ser única, diária, semanal ou mensal. O dia 31 não ocorre em meses que não o possuem.
- Os lembretes de uma ocorrência pendente se repetem no intervalo configurado; há um aviso prévio opcional e perfis de som por tarefa.
- A ausência da permissão de notificações impede os avisos; sem alarmes exatos, eles podem atrasar.
- A versão Android não compartilha dados com a versão web e não depende de login ou internet.

## Evoluções futuras a avaliar

Backup e restauração local, diagnóstico dos avisos, adiamento, histórico, modo despertador e sincronização estão no escopo de possibilidades, mas dependem de definição e implementação próprias. A prioridade escolhida para esta etapa é a interface.

## Validação necessária

Verificar estados vazio e preenchido, criação e edição, ações sobre ocorrências, confirmação de encerramento e permissão negada ou concedida. Avaliar tamanhos de tela, ampliação de fonte, navegação por leitor de tela e formulário com teclado aberto. Validar alarmes, reinício e economia de bateria em um aparelho Android real; compilação e testes unitários não comprovam esses comportamentos.
