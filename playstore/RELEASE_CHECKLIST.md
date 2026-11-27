# Checklist de publicação na Play Store

Este documento separa o que pode ser gerado no repositório das etapas que exigem acesso do responsável ao Play Console.

## Pacote e assinatura

- [ ] Gerar `app-release.apk` para download direto e `app-release.aab` para envio ao Play Console;
- [ ] Assinar os dois artefatos com a chave protegida definida em `android/keystore.properties`;
- [ ] Manter a chave e suas senhas fora do Git e criar uma cópia de segurança protegida;
- [ ] Confirmar `versionCode` e `versionName`; incrementar o código a cada novo envio;
- [ ] Verificar `targetSdkVersion 36`, exigido para novos apps desde 31 de agosto de 2026;
- [ ] Revisar o relatório de lint e executar os testes unitários;
- [ ] Testar o APK de release em aparelhos reais antes do envio.

## Assinatura do Google Play

Ativar o Play App Signing no primeiro envio. Guardar a distinção entre a chave de upload e a chave de assinatura do aplicativo. Se o APK distribuído pelo site e o pacote da Play Store forem assinados por chaves diferentes, a troca entre os canais poderá exigir desinstalação. Definir a estratégia de assinatura antes de formar uma base de usuários.

## Cadastro do aplicativo

- [ ] Informar nome, idioma padrão, tipo aplicativo e modelo gratuito;
- [ ] Completar verificação e dados públicos da conta de desenvolvedor;
- [ ] Informar e-mail de contato do desenvolvedor;
- [ ] Usar os textos de `store-listing.md`;
- [ ] Informar a política em `https://neto-oliveira.github.io/LirouReminder/privacy.html`;
- [ ] Informar que todo o conteúdo está acessível sem login;
- [ ] Declarar que o aplicativo não contém anúncios;
- [ ] Preencher classificação de conteúdo, público-alvo e questionários de saúde aplicáveis;
- [ ] Preencher a declaração de apps de saúde, descrevendo o aplicativo como organizador de lembretes, sem diagnóstico ou prescrição;
- [ ] Justificar alarmes exatos pela função principal de lembretes de medicamentos, se o console solicitar.

## Segurança dos dados

Cenário esperado para esta versão: sem coleta ou compartilhamento de dados pelo desenvolvedor, sem internet, anúncios ou rastreamento; medicação e histórico permanecem no aparelho e backup está desabilitado.

- [ ] Conferir o manifesto final e o comportamento da versão de release antes de responder ao formulário Segurança dos dados;
- [ ] Declarar as permissões de notificações, vibração, inicialização e alarmes de acordo com o uso real;
- [ ] Revisar a política de privacidade sempre que uma versão alterar esse comportamento.

## Recursos gráficos

- [x] Ícone de alta resolução de 512 × 512 px (`playstore/assets/icon-512.png`);
- [x] Imagem de destaque de 1024 × 500 px (`playstore/assets/feature-graphic-1024x500.png`);
- [ ] Recapturar as telas reais (`playstore/assets/screenshots/`) na versão final de release (com o novo ícone, Rotina de hoje, Histórico, datas em pt-BR, modo claro/escuro e notificação expandida);
- [ ] Não usar mockups promocionais como substitutos das capturas reais exigidas pela loja.

## Testes funcionais obrigatórios antes da publicação

- [ ] Criar, editar, pausar, retomar e excluir uma medicação;
- [ ] Primeira dose futura e primeira dose no passado;
- [ ] Som característico, vibração e abertura do aplicativo pela notificação;
- [ ] Ações Tomei e Adiar 10 min sem duplicar os próximos alarmes;
- [ ] Permissão de notificações negada e posteriormente concedida;
- [ ] Alarmes exatos autorizados e não autorizados;
- [ ] Reinicialização do aparelho e alteração de fuso/horário;
- [ ] Modo de economia de bateria e fabricantes com gerenciamento agressivo;
- [ ] Temas claro e escuro, tamanhos de fonte e leitor de tela;
- [ ] Android 8.0 e pelo menos uma versão recente do Android.

## Envio e teste da loja

- [ ] Enviar o `.aab` para uma faixa de teste interno ou fechado;
- [ ] Verificar requisitos específicos de teste da conta de desenvolvedor antes da produção;
- [ ] Instalar a versão de teste pela Play Store e repetir os fluxos principais;
- [ ] Revisar avisos de pré-lançamento, políticas e falhas de dispositivos;
- [ ] Somente então promover a versão para produção.

Referência oficial do nível de API: https://support.google.com/googleplay/android-developer/answer/11926878
