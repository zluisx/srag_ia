"use strict";

function tabelaGestao(pai, colunas, linhas, tituloTabela) {
  if (!linhas.length) {
    pai.append(el("p", "Nenhum registro encontrado.", "legenda"));
    return;
  }
  const regiao = el("div", undefined, "tabela");
  regiao.tabIndex = 0;
  regiao.setAttribute("role", "region");
  regiao.setAttribute("aria-label", tituloTabela);
  const tabela = el("table");
  tabela.append(el("caption", tituloTabela, "so"));
  const cab = tabela.createTHead().insertRow();
  for (const nome of colunas) {
    const th = el("th", nome);
    th.scope = "col";
    cab.append(th);
  }
  const corpo = tabela.createTBody();
  for (const linha of linhas) {
    const tr = corpo.insertRow();
    for (const valor of linha) tr.insertCell().append(valor ?? "—");
  }
  regiao.append(tabela);
  pai.append(regiao);
}

function campoGestao(form, nome, texto, tipo, opcoes) {
  const rotulo = el("label", texto);
  const input = el(opcoes ? "select" : "input");
  input.name = nome;
  if (opcoes) {
    for (const [valor, legenda] of opcoes) input.add(new Option(legenda, valor));
  } else {
    input.type = tipo;
  }
  rotulo.append(input);
  form.append(rotulo);
  return input;
}

function filtroPeriodo(pai) {
  const form = el("form", undefined, "painel filtros");
  campoGestao(form, "inicio", "De", "date");
  campoGestao(form, "fim", "Até", "date");
  pai.append(form);
  return form;
}

async function painelGestor() {
  titulo("Painel", "Atividade de análise e pedidos de revisão no período.");
  const form = filtroPeriodo(main), resumo = el("div");
  form.append(el("button", "Filtrar"));
  main.append(resumo);
  let sequencia = 0;
  async function carregar() {
    const vez = ++sequencia;
    const dados = await api("dashboard?" + filtrosDoForm(form));
    if (!resumo.isConnected || vez !== sequencia) return;
    resumo.replaceChildren();
    metricas(painel("Atividade", resumo), [
      [String(dados.totalRegistrosAnalisados), "Registros analisados"],
      [String(dados.totalPredicoes), "Predições"],
      [String(dados.pedidosRevisao), "Pedidos de revisão"],
    ]);
    tabelaGestao(painel("Faixas de risco", resumo), ["Faixa", "Predições", "Participação"],
      dados.predicoesPorFaixa.map(f => [f.faixa, f.total, pct(f.percentual / 100)]), "Predições por faixa");
    tabelaGestao(painel("Análises por usuário", resumo), ["Usuário", "Predições"],
      dados.analisesPorUsuario.map(u => [u.usuario, u.total]), "Análises por usuário");
    tabelaGestao(painel("Evolução diária", resumo), ["Dia", "Predições"],
      dados.evolucaoPorDia.map(d => [d.data.split("-").reverse().join("/"), d.total]), "Predições por dia");
  }
  form.onsubmit = executar(carregar);
  await carregar();
}

async function trilha(filtros = new URLSearchParams()) {
  titulo("Operações", "Consulte os eventos registrados pela aplicação.");
  const form = filtroPeriodo(main);
  campoGestao(form, "usuario", "E-mail do usuário", "email");
  campoGestao(form, "entidade", "Entidade", null, [
    ["", "Todas"], ["SESSAO", "Sessão"], ["CASO", "Caso"], ["PREDICAO", "Predição"],
    ["USUARIO", "Usuário"], ["AUDITORIA", "Auditoria"],
  ]);
  form.append(el("button", "Filtrar"));
  filtros.forEach((v, k) => { form.elements[k].value = v; });
  form.onsubmit = executar(() => trilha(filtrosDoForm(form)));
  const box = painel();
  await listarPagina(box, "auditoria/operacoes", filtros, 0, rows => {
    box.replaceChildren();
    tabelaGestao(box, ["Data e hora", "Ação", "Entidade", "Identificador", "Usuário", "Detalhe"],
      rows.map(o => [new Date(o.instante).toLocaleString("pt-BR"), o.acao, o.entidade, o.entidadeId, o.usuario, o.detalhe]),
      "Operações de auditoria");
  });
}

async function gerirUsuarios() {
  titulo("Usuários");
  const cadastro = painel("Criar conta"), form = el("form", undefined, "filtros");
  const email = campoGestao(form, "email", "E-mail", "email");
  email.required = true;
  email.autocomplete = "off";
  email.spellcheck = false;
  const senha = campoGestao(form, "senha", "Senha inicial", "password");
  senha.required = true;
  senha.minLength = 12;
  senha.autocomplete = "new-password";
  campoGestao(form, "perfil", "Perfil", null, [["OPERADOR", "Operador"], ["GESTOR", "Gestor"]]);
  form.append(el("button", "Criar conta"));
  cadastro.append(form);
  const box = painel("Contas cadastradas"), lista = el("div");
  box.append(lista);
  async function atualizar() {
    const contas = await api("usuarios");
    if (!lista.isConnected) return;
    lista.replaceChildren();
    const linhas = contas.map(u => {
      const acoes = el("div", undefined, "acoes");
      if (u.email !== sessao.email) {
        const perfil = u.perfil === "GESTOR" ? "OPERADOR" : "GESTOR";
        const alterar = async (rota, corpo, pergunta) => {
          if (!window.confirm(pergunta + " " + u.email + "?")) return;
          await api("usuarios/" + u.id + "/" + rota, "PUT", corpo);
          await atualizar();
        };
        acoes.append(botao("Alterar perfil", () => alterar("perfil", { perfil }, "Atribuir perfil " + perfil + " a")),
          botao(u.ativo ? "Desativar" : "Ativar", () => alterar(u.ativo ? "desativar" : "ativar",
            undefined, u.ativo ? "Desativar" : "Ativar")));
      }
      return [u.email, u.perfil, u.ativo ? "Ativa" : "Inativa", acoes];
    });
    tabelaGestao(lista, ["E-mail", "Perfil", "Situação", "Ações"], linhas, "Contas cadastradas");
  }
  form.onsubmit = executar(async () => {
    await api("usuarios", "POST", Object.fromEntries(new FormData(form)));
    form.reset();
    await atualizar();
    aviso("Conta criada.", "ok");
  });
  await atualizar();
}
