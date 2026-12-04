# LirouReminder

Aplicativo Android local para organizar medicação, rotina por dia da semana, provas e avaliações em um só lugar, no seu ritmo.

> Status: em desenvolvimento. A versão 0.5.2 reúne tutorial interativo na primeira abertura, Medicação com trava diária no botão **Tomei**, Rotina com acompanhamento de 30 minutos e Modo leve, Avaliações com micro-etapas, Histórico unificado estilo grade semanal com zoom interativo e navegação horizontal estilo Stories.

## Sobre o projeto

O LirouReminder reúne quatro áreas independentes de organização pessoal em um aplicativo nativo em Java, sem dependências externas de runtime e sem criação de conta. Todos os dados permanecem no banco SQLite local do aparelho, e cada área pode ser ativada ou pausada nas configurações mantendo o histórico salvo.

## Site do projeto

A apresentação oficial fica em `docs/` e é publicada com GitHub Pages:

**[neto-oliveira.github.io/LirouReminder](https://neto-oliveira.github.io/LirouReminder/)**

A política de privacidade está disponível em **[neto-oliveira.github.io/LirouReminder/privacy.html](https://neto-oliveira.github.io/LirouReminder/privacy.html)**.

Para visualizar localmente:

```bash
python -m http.server 8000 --directory docs
```

Depois, acesse `http://localhost:8000`.

## Funcionalidades da versão 0.5.2

- **Tutorial interativo na primeira abertura**: guia em 5 passos que apresenta a navegação por gestos, permite escolher quais módulos ativar e explica cada área, com opção de rever o tutorial a qualquer momento em Ajustes;
- **Navegação horizontal estilo Stories**: arraste 1:1 entre Medicação, Rotina, Avaliações, Histórico e Configurações com indicador flutuante de ícones que aparece ao navegar e se recolhe automaticamente;
- **Medicação completa**: cadastro com nome, dose e unidade (comprimido, cápsula, ml ou gotas), intervalos em horas, horários fixos, dias da semana, quinzenal, mensal e duração opcional, com cartão de próxima dose, lista de hoje, trava diária ao confirmar (**Tomei** → **Concluído**) e ações na notificação;
- **Rotina independente por dia da semana**: atividades separadas de segunda a domingo (com opção de copiar para outros dias), primeiro passo opcional, **Modo leve** (versão mínima para dias difíceis) e ações de um toque no aplicativo e na notificação (**Comecei**, **Modo leve**, **Concluí**, **Adiar** e **Não deu hoje**);
- **Acompanhamento de 30 minutos (dual-path)**: se você ainda não começou, pergunta se já iniciou reforçando o primeiro passo; se já começou, pergunta se você continua na atividade, quer concluir ou pausar (configurável em Ajustes);
- **Avaliações com micro-etapas**: provas, seminários, apresentações e trabalhos com disciplina/contexto opcional, checklist de etapas de preparação, horário configurável de lembrete e avisos 7, 5, 3 e 1 dia antes com botões **Fiz um passo** e **Lembrar depois**;
- **Histórico unificado sem culpa com zoom**: grade semanal rolável para medicação e atividades agrupadas da rotina, zoom por pinça e botões (`−`, `100%`, `+`) com exibição dos dias do mês ao ampliar, filtro por área, legenda com alto contraste nos temas claro e escuro, toque no dia para ver o resumo e contagem de **dias em que você apareceu**;
- **Ajustes e resiliência local**: toggles por módulo, tempo padrão de adiamento configurável (5, 10, 15 ou 30 min), arquivamento que preserva o histórico ao excluir itens, som próprio, temas claro/escuro acompanhando o sistema e reagendamento após reiniciar o aparelho ou mudar o fuso horário.

## Aplicativo Android

O diretório `android/` contém o aplicativo nativo em Java (Android SDK puro, zero dependências externas de runtime). Os dados são armazenados localmente em SQLite e SharedPreferences, sem conta ou login.

Configuração de build:

- `minSdk 26` e `targetSdk 36`;
- `versionCode 7` e `versionName 0.5.2`;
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
| Indigo Ink | `#27187e` | Tipografia, navegação, chips ativos (claro) e conclusão no heatmap (claro) |
| Cornflower Blue | `#758bfd` | Ações, detalhes e atividades iniciadas no heatmap |
| Periwinkle | `#aeb8fe` | Chips ativos (escuro), modo leve no heatmap (escuro) e fundos suaves |
| Platinum | `#f1f2f6` | Fundo principal (claro) e texto primário (escuro) |
| Princeton Orange | `#ff8600` | Chamadas para ação, modo leve no heatmap (claro) e conclusão no heatmap (escuro) |

Os SVGs da marca, das ilustrações e dos ícones do site estão em `docs/assets/`. Nenhuma fonte ou imagem externa é carregada.

O site possui modo claro e escuro, respeita inicialmente a preferência do sistema e salva a escolha feita pelo usuário no navegador.

## Download e versionamento do APK

A área de download do site consulta a versão pública mais recente do GitHub Releases. Quando uma versão contiver um arquivo com extensão `.apk`, o site habilita automaticamente o botão **Baixar APK** e exibe a versão e o tamanho do arquivo disponíveis para download.

Enquanto não houver uma release com APK, o botão permanecerá desabilitado com a indicação **APK em breve**. Nenhum arquivo de instalação fictício é disponibilizado.

Para publicar uma atualização, crie uma release no repositório, use uma tag de versão como `v0.5.2`, descreva as novidades e anexe o APK. Não é necessário alterar o HTML a cada atualização. Pacotes `.apk` e `.aab` não devem ser commitados; o canal de distribuição é o GitHub Releases.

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
