# LirouReminder

Aplicativo móvel para organizar medicamentos, horários e lembretes em uma rotina simples e clara.

> Status: em desenvolvimento. O primeiro módulo será dedicado aos lembretes de medicamentos.

## Sobre o projeto

O LirouReminder permitirá cadastrar medicamentos, definir quantidade por dose e horários, receber notificações e acompanhar a rotina do dia. A experiência está sendo planejada para reduzir atritos, com cadastro objetivo e ações rápidas como **Tomei** e **Adiar**.

## Site do projeto

A apresentação oficial fica em `docs/` e é publicada com GitHub Pages:

**[neto-oliveira.github.io/LirouReminder](https://neto-oliveira.github.io/LirouReminder/)**

Para visualizar localmente:

```bash
python -m http.server 8000 --directory docs
```

Depois, acesse `http://localhost:8000`.

## Funcionalidades planejadas para o MVP

- Cadastro de medicamentos, dose e unidade;
- Frequência configurável: horários fixos, dias específicos ou intervalos, como a cada 8 horas;
- Data e horário da primeira dose como referência para calcular os próximos lembretes;
- Data de início, duração opcional e possibilidade de pausar a rotina;
- Notificações locais nos horários calculados;
- Ações para confirmar ou adiar um lembrete;
- Tela com a rotina do dia e os próximos horários;
- Histórico das confirmações e dos adiamentos;
- Armazenamento local, sem exigir conexão para os lembretes.

## Identidade visual

| Cor | Hexadecimal | Uso principal |
| --- | --- | --- |
| Indigo Ink | `#27187e` | Tipografia, navegação e áreas de destaque |
| Cornflower Blue | `#758bfd` | Ações, detalhes e estados ativos |
| Periwinkle | `#aeb8fe` | Fundos suaves e elementos decorativos |
| Platinum | `#f1f2f6` | Fundo principal |
| Princeton Orange | `#ff8600` | Chamadas para ação e pontos de atenção |

Os SVGs da marca, da ilustração e dos ícones estão em `docs/assets/`. Não são utilizadas imagens ou fontes externas no site.

## Estrutura

```text
.
├── docs/
│   ├── assets/          # Marca, ilustração e ícones SVG
│   ├── index.html       # Página de apresentação
│   ├── styles.css       # Estilos responsivos
│   ├── script.js        # Navegação móvel e detalhes de interface
│   └── .nojekyll
└── README.md
```

## Publicação

O GitHub Pages usa a branch `main` e a pasta `/docs`. Alterações enviadas para essa branch atualizam o site automaticamente após a conclusão da publicação do Pages.
