# Interface do VellumHub

- Aplique variáveis de tema de `tokens.json` para cores e use os estilos do componente para os estados visuais.
- Edite a fonte DTCG e gere o CSS com `npm run tokens`.
- Preserve foco visível, nomes acessíveis e alvos de interação de pelo menos 44 px.
- Use elementos HTML nativos para botões, campos e seleções. Prefira controles com nome visível e texto direto.
- Use as capas do catálogo. A capa de fallback é decorativa e o título também aparece como texto.
- Em telas de livros e preferências, mantenha estado de erro e sucesso próximo ao controle acionado.

## Marca

O símbolo é um V feito de dois livros: o lido e o sugerido. A gota onde eles se cruzam é o motivo da recomendação.

- Desenhe o símbolo sempre com `Mark` (`src/Mark.tsx`). Ele é decorativo: o texto ao lado diz o que ele significa.
- `shape="closed"` (padrão) serve à logo e ao sinal do motivo. `shape="open"` serve só à ligação entre dois livros. Os quadros `loading1` a `loading3` pertencem ao `Loader`.
- Use pelo menos 20 px de altura. A logo usa 28 px.
- Sobre o fundo `brand`, passe `onBrand` para `Mark` e `Logo`.
- Use `Loader` nas esperas de tela inteira. Com `prefers-reduced-motion`, ele mostra só o segundo quadro.

## Papel das cores

- `canvas` é o fundo da página, `surface` o de campos e diálogos, `subtle` o de áreas de apoio, `track` o de trilhos e divisórias e `raised` o de camadas elevadas.
- `ink` é o texto principal e `muted` o de apoio. `line` é a borda discreta e `strong` a borda de campos.
- `accent` e `accent-hover` são o preenchimento da ação principal, com texto em `on-accent`. `link` é texto e ícone interativo ou selecionado, `cover` é o fundo da seleção e `focus` o contorno de foco.
- `danger` indica erro ou destruição e mantém contraste de 4,5:1 também sobre `subtle` e `track`. `on-danger` é o texto do botão destrutivo, `Button` com `variant="danger"`. Use-o só para confirmar uma ação que apaga dados.
- `you` é o livro lido, `next` o livro sugerido e `reason` a gota do motivo. Use os três só no símbolo.
- `brand` é o fundo onde a marca fala, com `on-brand` no texto, `on-brand-muted` no texto de apoio e `next-on-brand` no livro sugerido.
- `star` é a nota. `overlay` cobre a página atrás de um diálogo.
- Âmbar é só o motivo e a nota. `reason` nunca vira texto nem enfeite. No tema claro, `star` é mais escuro para manter contraste de 4,5:1.

## Sinal do motivo

- O `Mark` fechado marca o porquê de uma recomendação. Mostre-o uma vez por bloco, ao lado desse porquê.
- Filtros e outras seleções usam `Check`, só quando estão ativos.
- `BookLink` aparece só quando há um motivo verificável. Hoje, são os gêneros em comum. Sem eles, mostre o resumo do livro, sem o símbolo.

## Verificação visual

A fonte das cores e dimensões é `tokens.json`. Valores comuns ficam em `shared`.
Stylelint verifica o CSS usando as variáveis geradas como referência. ESLint impede estilos
inline em JSX. Aplique cores de SVG por classe e use currentColor para herdar a cor do texto.
O breakpoint de 767 px permanece na media query porque ela não aceita custom properties.
Use SearchField na busca e ReviewField para a resenha. Valide estados com teclado no Storybook.

A matriz de revisão em `visual-evidence/` inclui 390 × 844 e 1440 × 900, temas claro e escuro.
Compare com [Screens](https://www.figma.com/design/487r2eHcNSpL8iIMjLp5EM?node-id=3-5).
O login mantém o redirecionamento ao Auth. A recomendação explica somente sinais disponíveis.
As capas vêm do Catalog e recebem fallback quando ausentes. A confirmação e o progresso usam
controles acessíveis do navegador. Nunca use dados pessoais ou tokens reais nas capturas.
