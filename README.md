# LirouReminder

Aplicativo móvel para organizar medicamentos, horários e lembretes em uma rotina simples e clara.

> Status: em desenvolvimento. A versão 0.4.0 inclui medicação, rotina por dia da semana, avaliações e histórico.

## Sobre o projeto

O LirouReminder permite cadastrar medicamentos, definir a quantidade por dose e o intervalo entre as doses, receber notificações e acompanhar a rotina. A experiência foi pensada para reduzir atritos: sem conta, com cadastro objetivo e ações rápidas como **Tomei** e **Adiar 10 min** direto na notificação.

## Site do projeto

A apresentação oficial fica em `docs/` e é publicada com GitHub Pages:

**[neto-oliveira.github.io/LirouReminder](https://neto-oliveira.github.io/LirouReminder/)**

A política de privacidade está disponível em **[neto-oliveira.github.io/LirouReminder/privacy.html](https://neto-oliveira.github.io/LirouReminder/privacy.html)**.

Para visualizar localmente:

```bash
python -m http.server 8000 --directory docs
```

Depois, acesse `http://localhost:8000`.

## Funcionalidades da versão 0.4.0

- Cadastro de medicamentos com nome, quantidade por dose e unidade (comprimido, cápsula, ml ou gotas);
- Frequência configurável: intervalos em horas (como a cada 8 horas), horários fixos diários ou por dias (semanal, 1x semana, quinzenal e mensal);
- Data e horário da primeira dose e duração opcional em dias;
- Edição, pausa, retomada e exclusão de cada rotina;
- Seção **Rotina de hoje** com as doses do dia (previstas, confirmadas ou adiadas) e diálogo de **Histórico**;
- Notificações locais com som característico e vibração;
- Ações **Tomei** e **Adiar 10 min** diretamente na notificação;
- Reagendamento automático após reiniciar o aparelho ou alterar data, hora ou fuso;
- Armazenamento local, sem conta e sem exigir conexão;
- Navegação por gestos e botões entre Medicação, Rotina, Avaliações, Histórico e Configurações;
- Atividades independentes por dia da semana, com primeiro passo, duração e acompanhamento configurável;
- Notificações de início e acompanhamento de atividades, com ações Comecei, Concluí e Adiar 10 min;
- Cadastro de provas, seminários, apresentações e trabalhos, com lembretes de 7, 5, 3 e 1 dia antes;
- Heatmap de histórico por atividade, com dias programados, inícios e conclusões;
- Toggles independentes para pausar cada módulo sem apagar dados ou histórico.

## Aplicativo Android

O diretório `android/` contém o aplicativo nativo em Java, sem exigir conta ou login. A primeira versão utiliza armazenamento local para manter os medicamentos e os horários após fechar o aplicativo, notificações locais com som e vibração e temas claro/escuro acompanhando o sistema.

Configuração de build:

- `minSdk 26` e `targetSdk 36`;
- `versionCode 4` e `versionName 0.4.0`;
- APK para download direto e AAB para a Play Store;
- Assinatura de release configurada por `android/keystore.properties`, arquivo ignorado pelo Git;
- Ferramentas locais em `.tooling/`, também ignoradas pelo Git.

Para executar testes, lint e gerar os pacotes de debug e release:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/build-android.ps1 -Configuration all
```

Somente a compilação de debug:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/build-android.ps1
```

Os artefatos de release e seus hashes SHA-256 são copiados para `dist/`. A chave de assinatura e as senhas devem ter backup protegido e nunca ser enviadas ao repositório.

## Identidade visual

| Cor | Hexadecimal | Uso principal |
| --- | --- | --- |
| Indigo Ink | `#27187e` | Tipografia, navegação e áreas de destaque |
| Cornflower Blue | `#758bfd` | Ações, detalhes e estados ativos |
| Periwinkle | `#aeb8fe` | Fundos suaves e elementos decorativos |
| Platinum | `#f1f2f6` | Fundo principal |
| Princeton Orange | `#ff8600` | Chamadas para ação e pontos de atenção |

Os SVGs da marca, das ilustrações e dos ícones estão em `docs/assets/`. Não são utilizadas imagens ou fontes externas no site.

O site possui modo claro e escuro, respeita inicialmente a preferência do sistema e salva a escolha feita pelo usuário no navegador.

## Download e versionamento do APK

A área de download do site consulta a versão pública mais recente do GitHub Releases. Quando uma versão contiver um arquivo com extensão `.apk`, o site exibirá automaticamente:

- Número da versão definido pela tag da release;
- Data de publicação;
- Link para as notas da atualização;
- Botão para baixar o APK anexado.

Enquanto não houver uma release com APK, o botão permanecerá desabilitado com a indicação **APK em breve**. Nenhum arquivo de instalação fictício é disponibilizado.

Para publicar uma atualização, crie uma release no repositório, use uma tag de versão como `v0.1.0`, descreva as novidades e anexe o APK. Não é necessário alterar o HTML a cada atualização. Pacotes `.apk` e `.aab` não devem ser commitados; o canal de distribuição é o GitHub Releases.

## Estrutura

```text
.
├── android/             # Aplicativo Android nativo
├── docs/
│   ├── assets/          # Marca, ilustrações e ícones SVG
│   ├── index.html       # Página de apresentação e download
│   ├── privacy.html     # Política de privacidade
│   ├── styles.css       # Temas claro/escuro e estilos responsivos
│   ├── script.js        # Tema, navegação e versões do APK
│   └── .nojekyll
├── playstore/           # Textos, checklist e recursos da loja
├── scripts/
│   └── build-android.ps1
└── README.md
```

## Publicação

O GitHub Pages usa a branch `main` e a pasta `/docs`. Alterações enviadas para essa branch atualizam o site automaticamente após a conclusão da publicação do Pages.
