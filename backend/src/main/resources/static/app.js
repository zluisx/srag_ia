"use strict";
const $ = (q, root = document) => root.querySelector(q);
const main = $("#conteudo");
let sessao, meta, pagina, registro, timer, navId = 0, salvando = false;
const ALVO = "Paciente internado por SRAG que precisou de UTI em algum momento da internação.";
const pct = (n) =>
  (n * 100).toLocaleString("pt-BR", { maximumFractionDigits: 1 }) + "%";
function limparAviso() {
  clearTimeout(timer);
  $("#aviso").replaceChildren();
}
function aviso(texto, tipo = "erro") {
  const a = $("#aviso"),
    fechar = el("button", "×", "fechar");
  clearTimeout(timer);
  fechar.type = "button";
  fechar.setAttribute("aria-label", "Fechar aviso");
  fechar.onclick = limparAviso;
  a.dataset.tipo = tipo;
  a.setAttribute("role", tipo === "erro" ? "alert" : "status");
  a.setAttribute("aria-live", tipo === "erro" ? "assertive" : "polite");
  a.replaceChildren(el("span", texto), fechar);
  timer = setTimeout(limparAviso, tipo === "erro" ? 10000 : 5000);
}
function focarTitulo() {
  const h = $("h1", main);
  if (!h) return;
  h.tabIndex = -1;
  h.focus({ preventScroll: true });
  window.scrollTo(0, 0);
  document.title = h.textContent + " · Regulação SRAG";
}
async function requisicao(path, method, body, token) {
  const headers = { "Content-Type": "application/json" };
  if (token) headers.Authorization = "Bearer " + token;
  try {
    return await fetch("/api/" + path, {
      method, headers, body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new Error("Sem conexão com o servidor. Tente novamente.");
  }
}

let renovando;
async function renovar(atual) {
  const r = await requisicao("refresh", "POST", { refreshToken: atual.refreshToken });
  if (!r.ok) {
    if (r.status === 401 && sessao === atual) sair();
    throw new Error(r.status === 401 ? "A sessão expirou. Entre novamente." : "Falha ao renovar a sessão. Tente novamente.");
  }
  const par = await r.json();
  if (sessao === atual) Object.assign(atual, par);
}

async function api(path, method = "GET", body, respostaCompleta = false) {
  const atual = sessao, token = atual?.token;
  let r = await requisicao(path, method, body, token);
  if (r.status === 401 && atual && atual === sessao && atual.refreshToken) {
    if (token === atual.token) {
      renovando ??= renovar(atual).finally(() => { if (sessao === atual) renovando = null; });
      await renovando;
    }
    if (sessao !== atual) throw new Error("A sessão foi encerrada.");
    r = await requisicao(path, method, body, atual.token);
  }
  if (!r.ok) {
    const erro = await r.json().catch(() => ({}));
    if (r.status === 401 && atual && sessao === atual) sair();
    const ingles = /^(Invalid|Failed|Required|Bad |Unsupported|Method|Internal|Request|Unauthorized|Forbidden|Not )/;
    const padrao = {
      400: "Os dados enviados são inválidos. Confira o formulário.",
      401: "Sessão ou credenciais inválidas.",
      403: "O perfil não tem acesso a este recurso.",
      404: "Registro não encontrado.",
      429: "Muitas tentativas. Aguarde alguns minutos.",
    };
    const e = new Error(
      (erro.detail && !ingles.test(erro.detail) ? erro.detail : null) ||
        padrao[r.status] ||
        (r.status >= 500
          ? "O servidor encontrou um erro. Tente novamente."
          : "A solicitação falhou (" + r.status + ")."),
    );
    e.status = r.status;
    throw e;
  }
  return respostaCompleta ? r : r.status === 204 ? null : r.json();
}
function executar(fn) {
  return async (event) => {
    event?.preventDefault();
    limparAviso();
    const controle = event?.submitter || event?.currentTarget;
    if (controle instanceof HTMLButtonElement) controle.disabled = true;
    try {
      await fn(event);
    } catch (e) {
      aviso(e.message);
    } finally {
      if (controle instanceof HTMLButtonElement) controle.disabled = false;
    }
  };
}
function el(tag, texto, classe) {
  const n = document.createElement(tag);
  if (texto !== undefined) n.textContent = texto;
  if (classe) n.className = classe;
  return n;
}
function botao(texto, fn, classe = "sec", rotulo) {
  const b = el("button", texto, classe);
  b.type = "button";
  if (rotulo) b.setAttribute("aria-label", rotulo);
  b.onclick = executar(fn);
  return b;
}
function carregando(ligado) {
  main.toggleAttribute("aria-busy", ligado);
  if (ligado) main.append(el("p", "Carregando…", "legenda carregando"));
  else $(".carregando", main)?.remove();
}
function vazio(pai, titulo, texto, acao) {
  const caixa = el("div", undefined, "vazio");
  caixa.append(el("strong", titulo), el("p", texto));
  if (acao) caixa.append(acao);
  pai.replaceChildren(caixa);
}
function template(id) {
  main.replaceChildren($("#" + id).content.cloneNode(true));
}
async function encerrarSessao() {
  const atual = sessao;
  if (renovando) await renovando;
  if (atual && atual === sessao) {
    const r = await requisicao("logout", "POST", { refreshToken: atual.refreshToken });
    if (!r.ok) throw new Error("Falha ao encerrar a sessão. Tente novamente.");
    sair();
  }
}
function sair() {
  renovando = null;
  sessao = meta = registro = pagina = null;
  navId++;
  $("#menu").hidden = true;
  $("#lateral").hidden = true;
  $("#identidade").replaceChildren();
  limparAviso();
  document.title = "Regulação SRAG";
  template("login");
  const campos = [...document.querySelectorAll("#entrar input")],
    erroEntrar = $("#erroEntrar");
  campos.forEach((c) =>
    c.addEventListener("input", () => {
      erroEntrar.hidden = true;
      campos.forEach((x) => x.removeAttribute("aria-invalid"));
    }),
  );
  campos[0].focus();
  $("#entrar").onsubmit = executar(async (e) => {
    let login;
    try {
      login = await api(
        "login",
        "POST",
        Object.fromEntries(new FormData(e.target)),
      );
    } catch (erro) {
      erroEntrar.textContent = erro.message;
      erroEntrar.hidden = false;
      campos.forEach((c) => {
        c.setAttribute("aria-invalid", "true");
        c.setAttribute("aria-describedby", "erroEntrar");
      });
      campos[1].value = "";
      campos[1].focus();
      return;
    }
    sessao = login;
    try {
      meta = await api("modelo");
    } catch (erro) {
      sessao = meta = null;
      throw erro;
    }
    const quem = el("div", undefined, "quem"),
      dados = el("div");
    quem.append(el("span", login.email[0].toUpperCase(), "avatar"), dados);
    dados.append(
      el("strong", login.email),
      el("span", login.perfil === "GESTOR" ? "Gestor" : "Operador"),
    );
    $("#identidade").replaceChildren(quem, botao("Sair", encerrarSessao, "sec"));
    await navegar(login.perfil === "GESTOR" ? "Auditoria" : "Nova análise");
  });
}
const ICONES = {
  "Nova análise": "M12 5v14M5 12h14",
  "Meus registros": "M6 3h9l4 4v14H6zM14 3v5h5M9 13h6M9 17h6",
  "Histórico": "M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5M12 7v5l3 2",
  "Auditoria": "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6zM9 12l2 2 4-4",
  "Painel": "M3 20h18M6 16v-4M12 16V5M18 16V9",
  "Operações": "M4 6h16M4 12h16M4 18h16",
  "Usuários": "M8 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8M2 21v-2a6 6 0 0 1 12 0v2M16 7a3 3 0 0 1 0 6M17 16a5 5 0 0 1 5 5",
  "Transparência": "M3 20V10M9 20V4M15 20v-7M21 20V8",
  "Privacidade": "M6 11h12v9H6zM8 11V8a4 4 0 0 1 8 0v3",
};
function icone(nome) {
  const ns = "http://www.w3.org/2000/svg",
    svg = document.createElementNS(ns, "svg"),
    p = document.createElementNS(ns, "path");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("aria-hidden", "true");
  svg.setAttribute("class", "icone");
  p.setAttribute("d", ICONES[nome]);
  svg.append(p);
  return svg;
}
function navegar(nome) {
  pagina = nome;
  navId++;
  limparAviso();
  const nav = $("#menu");
  nav.hidden = false;
  $("#lateral").hidden = false;
  nav.replaceChildren();
  const itens = [
    "Nova análise",
    "Meus registros",
    "Histórico",
    ...(sessao.perfil === "GESTOR" ? ["Auditoria", "Painel", "Operações", "Usuários"] : []),
    "Transparência",
    "Privacidade",
  ];
  itens.forEach((item) => {
    const b = botao("", () => navegar(item), "");
    b.append(icone(item), el("span", item));
    if (item === nome) b.setAttribute("aria-current", "page");
    nav.append(b);
  });
  if (window.matchMedia("(max-width: 860px)").matches)
    $("[aria-current]", nav)?.scrollIntoView?.({ inline: "center", block: "nearest" });
  const telas = {
    "Nova análise": () => ficha(),
    "Meus registros": listarCasos,
    "Histórico": historico,
    "Auditoria": () => auditoria(),
    "Painel": painelGestor,
    "Operações": trilha,
    "Usuários": gerirUsuarios,
    "Transparência": transparencia,
    "Privacidade": privacidade,
  };
  return Promise.resolve(telas[nome]()).then(focarTitulo);
}
function ficha(caso) {
  registro = caso?.id || null;
  template("ficha");
  if (registro) $("#tituloFicha").textContent = "Editar registro " + registro;
  meta.idades.forEach((nome, i) =>
    $("#idade").add(new Option(nome, String(i))),
  );
  if (caso) $("#idade").value = caso.entrada.idade;
  meta.ordem.forEach((campo) => {
    const linha = el("div", undefined, "sinal"),
      grupo = el("div", undefined, "seg"),
      atual = caso?.entrada.sinais[campo] || "9";
    linha.append(el("span", meta.sinais[campo]), grupo);
    grupo.setAttribute("role", "radiogroup");
    grupo.setAttribute("aria-label", meta.sinais[campo]);
    for (const [v, t] of Object.entries(meta.dominio_sinais)) {
      const id = "s-" + campo + "-" + v,
        r = el("input");
      r.type = "radio";
      r.name = campo;
      r.value = v;
      r.id = id;
      r.checked = v === atual;
      const l = el("label", v === "9" ? "Não informado" : t);
      l.htmlFor = id;
      grupo.append(r, l);
    }
    $("#sinais").append(linha);
  });
  meta.ordem_comorbidades.forEach((campo) => {
    const label = el("label", meta.comorbidades[campo], "comorbidade"),
      c = el("input");
    c.type = "checkbox";
    c.dataset.campo = campo;
    c.checked = caso?.entrada.comorbidades?.[campo] === "1";
    label.prepend(c);
    $("#comorbidades").append(label);
  });
  const form = $("#formCaso"),
    erroForm = $("#erroForm");
  const contar = () => {
    const n = Object.values(Object.fromEntries(new FormData(form))).filter(
      (v) => v !== "9" && v !== "",
    ).length;
    $("#contador").textContent = n + " de " + meta.ordem.length + " sinais informados";
    erroForm.hidden = true;
  };
  form.addEventListener("change", contar);
  contar();
  async function salvar(analisar) {
    if (salvando || !form.reportValidity()) return;
    const sinais = Object.fromEntries(new FormData(form));
    if (Object.values(sinais).every((v) => v === "9")) {
      erroForm.textContent =
        "Informe ao menos um sinal conhecido: marque Sim ou Não em pelo menos um item.";
      erroForm.hidden = false;
      $(".seg input", form).focus();
      return;
    }
    const comorbidades = Object.fromEntries(
      [...document.querySelectorAll("#comorbidades input")].map((c) => [c.dataset.campo, c.checked ? "1" : "2"]),
    );
    const entrada = { idade: Number($("#idade").value), sinais, comorbidades };
    salvando = true;
    try {
      const c = await api(
        registro ? "casos/" + registro : "casos",
        registro ? "PUT" : "POST",
        entrada,
      );
      registro = c.id;
      if (analisar)
        mostrarResultado(
          await api("casos/" + registro + "/predicoes", "POST"),
          () => listarCasos().then(focarTitulo),
        );
      else {
        await navegar("Meus registros");
        aviso("Registro " + c.id + " salvo.", "ok");
      }
    } finally {
      salvando = false;
    }
  }
  form.onsubmit = executar(() => salvar(true));
  $("#salvar").onclick = executar(() => salvar(false));
  focarTitulo();
}
function titulo(nome, descricao) {
  main.replaceChildren(el("h1", nome));
  if (descricao) main.append(el("p", descricao));
}
function painel(titulo, pai = main) {
  const n = el("section", undefined, "painel");
  if (titulo) n.append(el("h2", titulo));
  pai.append(n);
  return n;
}
const classeFaixa = (f) =>
  "faixa faixa-" + ({ Baixo: "baixo", "Médio": "medio", Alto: "alto" }[f] || "baixo");
function metricas(pai, pares) {
  const box = el("div", undefined, "metricas");
  pai.append(box);
  for (const [v, t] of pares) {
    const n = el("div", undefined, "metrica");
    const forte = el("strong", v, "numero");
    if (["Baixo", "Médio", "Alto"].includes(v)) {
      forte.textContent = "";
      forte.append(el("span", v, classeFaixa(v)));
      forte.style.margin = "5px 0";
    }
    n.append(forte, el("span", t));
    box.append(n);
  }
}
function mostrarResultado(p, voltar) {
  titulo(
    "Resultado da análise",
    "Registro " + p.caso + " · " + new Date(p.instante).toLocaleString("pt-BR"),
  );
  if (voltar) main.prepend(botao("← Voltar à lista", voltar, "sec voltar"));
  const r = p.resultado,
    box = painel();
  box.classList.add("resultado");
  const classe = { Baixo: "baixo", "Médio": "medio", Alto: "alto" }[r.faixa] || "baixo",
    medidor = el("div", undefined, "medidor " + classe),
    ns = "http://www.w3.org/2000/svg",
    svg = document.createElementNS(ns, "svg"),
    trilho = document.createElementNS(ns, "circle"),
    arco = document.createElementNS(ns, "circle"),
    C = 2 * Math.PI * 52;
  svg.setAttribute("viewBox", "0 0 120 120");
  svg.setAttribute("aria-hidden", "true");
  for (const c of [trilho, arco]) {
    c.setAttribute("cx", "60");
    c.setAttribute("cy", "60");
    c.setAttribute("r", "52");
  }
  trilho.setAttribute("class", "trilho");
  arco.setAttribute("class", "arco");
  arco.setAttribute("stroke-dasharray", C + " " + C);
  arco.setAttribute("stroke-dashoffset", C * (1 - Math.min(1, r.probabilidade)));
  svg.append(trilho, arco);
  const centro = el("div", undefined, "centro");
  centro.setAttribute("aria-hidden", "true");
  centro.append(el("strong", pct(r.probabilidade)), el("span", "probabilidade"));
  medidor.setAttribute("role", "img");
  medidor.setAttribute(
    "aria-label",
    "Probabilidade de internação em UTI: " + pct(r.probabilidade) + ", risco " + r.faixa.toLowerCase(),
  );
  medidor.append(svg, centro);
  const texto = el("div", undefined, "leitura");
  texto.append(
    el("small", r.versao === meta.versao ? ALVO : "Internação em UTI · versão anterior do modelo"),
    el("span", "Risco " + r.faixa.toLowerCase(), classeFaixa(r.faixa)),
    el(
      "p",
      "Estimativa a partir da faixa etária, dos sinais e das doenças prévias registrados na internação.",
    ),
    ...(r.versao === meta.versao && meta.faixas_teste?.[r.faixa]
      ? [el("p", "Nos dados de teste, cerca de " + pct(meta.faixas_teste[r.faixa].taxa_uti) + " dos pacientes da faixa " +
          r.faixa.toLowerCase() + " precisaram de UTI.")]
      : []),
    el(
      "p",
      r.versao !== meta.versao ? "Faixa registrada pela versão " + r.versao : "Faixas: baixo abaixo de " +
        pct(meta.limiar) +
        " · médio de " +
        pct(meta.limiar) +
        " a " +
        pct(meta.alto) +
        " · alto a partir de " +
        pct(meta.alto),
      "legenda",
    ),
  );
  box.append(medidor, texto);
  const nota = el("div", undefined, "nota");
  nota.append(
    el(
      "p",
      "Apoio acadêmico à decisão. A avaliação do caso e a decisão sobre leitos cabem à equipe responsável.",
    ),
  );
  main.append(nota);
  const fatores = painel("Fatores da estimativa");
  fatores.append(
    el(
      "p",
      "Quanto cada resposta muda a probabilidade, em pontos percentuais, em comparação com o caso mais comum nos dados de treino. As demais respostas ficam como foram informadas.",
    ),
  );
  const lista = el("ul", undefined, "listaFatores"),
    maximo = Math.max(0.0001, ...r.fatores.map((f) => Math.abs(f.diferenca)));
  fatores.append(lista);
  for (const f of r.fatores) {
    const idade = f.campo === "idade",
      comorb = f.campo in meta.comorbidades,
      sn = { 1: "Sim", 2: "Não", 9: "Não" },
      rotulo = idade ? "Faixa etária" : comorb ? meta.comorbidades[f.campo] : meta.sinais[f.campo];
    const ref = idade
      ? meta.idades[Number(f.referencia)]
      : comorb
        ? sn[f.referencia]
        : meta.dominio_sinais[f.referencia];
    const valor = idade
      ? meta.idades[p.entrada.idade]
      : comorb
        ? sn[p.entrada.comorbidades?.[f.campo]] ?? "Não"
        : meta.dominio_sinais[p.entrada.sinais[f.campo]];
    const rot9 = (t) => (t === "Ignorado" ? "Não informado" : t);
    const sobe = f.diferenca > 0,
      li = el("li"),
      topo = el("div", undefined, "fator"),
      trilhoF = el("div", undefined, "desvio"),
      preench = el("i", undefined, sobe ? "sobe" : "desce"),
      numero = el("b");
    numero.append(
      (sobe ? "▲ +" : "▼ ") +
        (100 * f.diferenca).toLocaleString("pt-BR", {
          maximumFractionDigits: 2,
        }) +
        " p.p.",
      el("span", sobe ? " aumenta o risco" : " reduz o risco", "so"),
    );
    topo.append(el("span", rotulo + " · " + rot9(valor)), numero);
    preench.style.width = (Math.abs(f.diferenca) / maximo) * 50 + "%";
    trilhoF.setAttribute("aria-hidden", "true");
    trilhoF.append(preench);
    li.append(topo, trilhoF, el("small", "Referência: " + rot9(ref)));
    lista.append(li);
  }
  if (!r.fatores.length)
    fatores.append(
      el("p", "Os valores coincidem com as referências do modelo."),
    );
  const dono = p.usuario === sessao.email,
    acoes = el("div", undefined, "acoes");
  if (p.revisao)
    acoes.append(el("span", "Revisão humana solicitada", "selo selo-revisao"));
  else if (dono)
    acoes.append(
      botao(
        "Solicitar revisão humana",
        async () => {
          await api("predicoes/" + p.id + "/revisao", "PUT");
          mostrarResultado({ ...p, revisao: true }, voltar);
          aviso("Pedido de revisão registrado. O gestor o verá na auditoria.", "ok");
        },
        "",
      ),
    );
  if (dono) {
    acoes.append(
      botao("Nova análise", () => navegar("Nova análise"), "prim"),
      botao("Editar sinais", () => ficha({ id: p.caso, entrada: p.entrada }), "sec"),
      botao("Meus registros", () => navegar("Meus registros"), "sec"),
    );
  }
  main.append(acoes);
  if (!p.revisao && dono)
    main.append(el("p", "O gestor verá o pedido de revisão na auditoria.", "legenda"));
  if (!dono)
    main.append(
      el("p", "Pedidos de revisão são feitos pelo operador que criou o registro.", "legenda"),
    );
  main.append(el("p", "Versão " + r.versao, "legenda"));
  focarTitulo();
}
async function listarCasos() {
  titulo("Meus registros");
  const minha = navId;
  carregando(true);
  let rows, predicoes;
  try {
    [rows, predicoes] = await Promise.all([api("casos"), api("predicoes")]);
  } finally {
    if (pagina === "Meus registros" && minha === navId) carregando(false);
  }
  if (pagina !== "Meus registros" || minha !== navId) return;
  const ultima = {};
  for (const r of predicoes) if (!ultima[r.caso]) ultima[r.caso] = r;
  const box = painel("Admissões cadastradas");
  if (!rows.length) {
    const vz = el("div");
    vazio(
      vz,
      "Nenhum registro ainda",
      "Cadastre uma admissão fictícia para consultar a estimativa de risco.",
      botao("Criar primeira análise", () => navegar("Nova análise"), ""),
    );
    box.append(vz);
  }
  const voltar = () => listarCasos().then(focarTitulo);
  rows.forEach((c) => {
    const linha = el("div", undefined, "linhaCaso"),
      resumo = el("div", undefined, "resumo"),
      topo = el("div", undefined, "titulo"),
      a = el("div", undefined, "acoes"),
      u = ultima[c.id];
    topo.append(
      el("span", "Registro " + c.id),
      u ? el("span", u.resultado.faixa, classeFaixa(u.resultado.faixa)) : el("span", "Não analisado", "selo"),
    );
    resumo.append(
      topo,
      el(
        "span",
        meta.idades[c.entrada.idade] +
          (u ? " · última análise em " + new Date(u.instante).toLocaleString("pt-BR") : ""),
        "legenda",
      ),
    );
    linha.append(resumo, a);
    const normal = () => {
      a.replaceChildren(
        botao(
          u ? "Reanalisar" : "Analisar",
          async () => {
            try {
              mostrarResultado(await api("casos/" + c.id + "/predicoes", "POST"), voltar);
            } catch (e) {
              if (e.status === 404) await listarCasos();
              throw e;
            }
          },
          "prim",
          (u ? "Reanalisar" : "Analisar") + " registro " + c.id,
        ),
        ...(u
          ? [botao("Ver resultado", () => mostrarResultado(u, voltar), "sec", "Ver último resultado do registro " + c.id)]
          : []),
        botao("Editar", () => ficha(c), "sec", "Editar registro " + c.id),
        botao("Arquivar", () => confirmar(), "sec discreto", "Arquivar registro " + c.id),
      );
    };
    const confirmar = () => {
      const cancelar = botao("Cancelar", normal, "sec"),
        caixa = el("div", undefined, "confirma");
      caixa.append(
        el("span", "Arquivar registro " + c.id + "? As predições serão preservadas."),
        botao(
          "Confirmar arquivamento",
          async () => {
            await api("casos/" + c.id, "DELETE");
            await listarCasos();
            aviso("Registro " + c.id + " arquivado.", "ok");
            focarTitulo();
          },
          "perigo",
        ),
        cancelar,
      );
      a.replaceChildren(caixa);
      cancelar.focus();
    };
    normal();
    box.append(linha);
  });
}
function tabela(rows, pai, voltar, vazioAcao) {
  pai.replaceChildren();
  if (!rows.length) {
    vazio(
      pai,
      "Nenhuma predição encontrada",
      vazioAcao ? "Nenhum resultado para estes filtros." : "As análises realizadas aparecerão aqui.",
      vazioAcao,
    );
    return;
  }
  const wrapper = el("div", undefined, "tabela"),
    t = el("table"),
    legenda = el("caption", "Predições realizadas", "so"),
    head = t.createTHead().insertRow();
  t.prepend(legenda);
  wrapper.tabIndex = 0;
  wrapper.setAttribute("role", "region");
  wrapper.setAttribute("aria-label", "Tabela de predições, role horizontalmente se necessário");
  ["Registro", "Risco", "Data e hora", "Usuário", "Revisão", "Ações"].forEach((s, i) => {
    const th = el("th", s, i === 5 ? "so" : undefined);
    th.scope = "col";
    head.append(th);
  });
  const body = t.createTBody();
  rows.forEach((r) => {
    const tr = body.insertRow(),
      th = el("th", String(r.caso)),
      quando = new Date(r.instante).toLocaleString("pt-BR");
    th.scope = "row";
    tr.append(th);
    tr.insertCell().append(el("span", r.resultado.faixa, classeFaixa(r.resultado.faixa)));
    tr.insertCell().textContent = quando;
    tr.insertCell().textContent = r.usuario;
    tr.insertCell().append(
      r.revisao ? el("span", "Solicitada", "selo selo-revisao") : el("span", "—", "legenda"),
    );
    tr.insertCell().append(
      botao("Detalhes", () => mostrarResultado(r, voltar), "sec", "Detalhes do registro " + r.caso + ", " + quando),
    );
  });
  wrapper.append(t);
  pai.append(wrapper);
}
async function listarPagina(box, rota, filtros, paginaLista, renderizar) {
  const pedido = new URLSearchParams(filtros);
  pedido.set("page", paginaLista);
  pedido.set("size", 20);
  const r = await api(rota + "?" + pedido, "GET", undefined, true);
  const linhas = await r.json();
  if (!box.isConnected) return;
  const total = Number(r.headers.get("X-Total-Count"));
  const paginas = Math.max(1, Math.ceil(total / 20));
  renderizar(linhas, paginaLista);
  if (paginas === 1) return;
  const rodape = el("div", undefined, "acoes");
  const ir = n => listarPagina(box, rota, filtros, n, renderizar);
  const anterior = botao("Anterior", () => ir(paginaLista - 1));
  const proxima = botao("Próxima", () => ir(paginaLista + 1));
  anterior.disabled = paginaLista === 0;
  proxima.disabled = paginaLista + 1 >= paginas;
  rodape.append(anterior, el("span", "Página " + (paginaLista + 1) + " de " + paginas), proxima);
  box.append(rodape);
}

async function historico(paginaLista = 0) {
  titulo("Histórico", "Predições realizadas pela sua conta.");
  const box = painel();
  await listarPagina(box, "predicoes", {}, paginaLista, (rows, n) =>
    tabela(rows, box, () => historico(n).then(focarTitulo)));
}

function filtrosDoForm(form) {
  return new URLSearchParams([...new FormData(form)].filter(([,v]) => v !== ""));
}
async function auditoria(filtros = new URLSearchParams(), paginaLista = 0) {
  template("auditoria");
  const form = $(".filtros"), box = $("#lista");
  filtros.forEach((v, k) => { form.elements[k].value = v; });
  form.onsubmit = executar(() => auditoria(filtrosDoForm(form)));
  form.append(botao("Exportar CSV", async () => {
    const r = await api("auditoria/export.csv?" + filtrosDoForm(form), "GET", undefined, true);
    const url = URL.createObjectURL(await r.blob());
    const link = el("a");
    link.href = url;
    link.download = "auditoria.csv";
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }));
  await listarPagina(box, "auditoria", filtros, paginaLista, (rows, n) => tabela(rows, box,
    () => auditoria(filtros, n).then(focarTitulo),
    filtros.size ? botao("Limpar filtros", () => auditoria()) : undefined));
}
function bloco(titulo, paragrafos) {
  const b = painel(titulo);
  b.classList.add("lido");
  for (const t of paragrafos) b.append(el("p", t));
  return b;
}
function marcas(pai, itens) {
  const ul = el("ul", undefined, "marcas");
  for (const t of itens) ul.append(el("li", t));
  pai.append(ul);
}
function importanciaGlobal() {
  const b = painel("Importância global das variáveis");
  b.append(
    el(
      "p",
      "Mede quanto a precisão média do modelo cai no treino quando uma variável é embaralhada. Quanto maior a queda, mais o modelo depende dela. Sinais parecidos dividem a importância entre si, então um valor baixo não prova que o sinal seja irrelevante.",
    ),
  );
  const imp = meta.importancia_ap || {},
    ordenados = ["idade", ...meta.ordem]
      .filter((c) => c in imp)
      .sort((a, c) => imp[c] - imp[a]),
    maximo = Math.max(0.0001, ...ordenados.map((c) => Math.abs(imp[c]))),
    ul = el("ul", undefined, "importancia");
  for (const c of ordenados) {
    const v = imp[c],
      num = v.toLocaleString("pt-BR", { minimumFractionDigits: 4, maximumFractionDigits: 4 }),
      li = el("li"),
      topo = el("div", undefined, "fator"),
      trilho = el("div", undefined, "desvio barra"),
      preench = el("i", undefined, "sobe");
    topo.append(el("span", c === "idade" ? "Faixa etária" : (meta.sinais[c] ?? meta.comorbidades[c])), el("b", num));
    preench.style.width = (Math.max(0, v) / maximo) * 100 + "%";
    trilho.setAttribute("aria-hidden", "true");
    trilho.append(preench);
    li.append(topo, trilho);
    ul.append(li);
  }
  b.append(
    ul,
    el(
      "p",
      "Valores em queda de precisão média (AP) no treino. Valor próximo de zero ou negativo indica que embaralhar a variável quase não alterou o desempenho.",
      "legenda",
    ),
  );
}
function transparencia() {
  titulo(
    "Transparência",
    "Como o modelo foi construído, o que ele usa e onde ele não deve ser usado.",
  );
  let b = painel("Desempenho no teste reservado"),
    t = meta.teste;
  metricas(b, [
    [pct(t.sensibilidade), "Sensibilidade"],
    [pct(t.precisao), "Precisão dos alertas"],
    [String(meta.n_teste), "Notificações no teste"],
  ]);
  b.append(
    el(
      "p",
      "O modelo detectou " +
        t.vp +
        " internações em UTI, deixou de sinalizar " +
        t.fn +
        " e gerou " +
        t.fp +
        " falsos alertas.",
    ),
  );
  bloco("Dados usados", [
    "Fonte: SIVEP-Gripe, extrato público de SRAG do OpenDataSUS, do Ministério da Saúde. Arquivo " +
      meta.arquivo +
      ", extrato de 23/11/2026.",
    "Recorte: notificações do Nordeste com hospitalização confirmada e admissão em " + meta.ano_admissao + ". Depois dos filtros, " +
      (meta.n_treino + meta.n_teste) +
      " notificações: " +
      meta.n_treino +
      " para treino e " +
      meta.n_teste +
      " para teste.",
    "Unidade de análise: uma notificação de SRAG com hospitalização.",
    ALVO,
    "Modelo: " + meta.modelo + ", versão " + meta.versao + ".",
  ]);
  b = painel("Variáveis usadas");
  b.classList.add("lido");
  b.append(
    el(
      "p",
      "A estimativa usa a faixa etária, seis sinais e doze doenças prévias registrados na internação. O estado não é usado. Nenhum nome, documento ou texto livre entra no modelo. Doença prévia não registrada conta como ausente.",
    ),
  );
  marcas(b, ["Faixa etária", ...meta.ordem.map((c) => meta.sinais[c]), ...meta.ordem_comorbidades.map((c) => meta.comorbidades[c])]);
  importanciaGlobal();
  bloco("Limitações", [
    "O resultado é uma estimativa retrospectiva (" +
      meta.positivos_teste +
      " eventos no teste). A separação entre casos é modesta, e o teste é do mesmo período e da mesma região do treino.",
    "Nos eventos do mesmo dia, a base não informa se o registro dos sinais antecedeu a decisão de UTI.",
    "O desfecho depende da oferta de leitos e das práticas locais. Faltam validação externa, avaliação prospectiva e calibração por hospital.",
    "Faixa média a partir de " + pct(meta.limiar) + " e alta a partir de " + pct(meta.alto) + ".",
  ]);
  bloco("Usos indevidos", [
    "Não use o sistema para indicar, negar ou reservar um leito individual, nem como único critério de triagem.",
    "O uso se limita à demonstração acadêmica. A decisão sobre o caso cabe sempre à equipe responsável.",
  ]);
  bloco("Documentação completa", [
    "O model card completo está em docs/model-card.md, no repositório do projeto.",
  ]);
}
function privacidade() {
  titulo("Privacidade", "Como o demonstrador trata os dados que recebe.");
  bloco("Finalidade do tratamento", [
    "Os dados são tratados apenas para estimar o risco de internação em UTI em uma demonstração acadêmica e para auditar os resultados e os pedidos de revisão. Não há outro uso previsto.",
  ]);
  const b = painel("Dados coletados");
  b.classList.add("lido");
  b.append(el("p", "Cada análise registra:"));
  marcas(b, [
    "faixa etária, seis sinais e doze doenças prévias (dado de saúde, sensível) da internação;",
    "estimativa, faixa de risco e fatores explicativos;",
    "versão do modelo, conta solicitante e horário.",
  ]);
  b.append(el("p", "Use casos fictícios nas demonstrações."));
  bloco("Quem acessa", [
    "O operador acessa seus próprios registros. O gestor consulta o histórico geral para auditar resultados e pedidos de revisão.",
  ]);
  bloco("Retenção", [
    "Os registros ficam durante a avaliação acadêmica. A equipe responsável deve eliminar o banco e suas cópias até 30 dias após a avaliação final.",
  ]);
  bloco("Revisão humana", [
    "Para pedir revisão, abra o resultado e use o botão de revisão humana. O pedido aparece na auditoria do gestor, que o encaminha à equipe responsável. O parecer é comunicado fora do sistema (procedimento proposto pela equipe para uso real).",
  ]);
  bloco("Base legal e direitos (LGPD)", [
    "O tratamento segue a Lei Geral de Proteção de Dados (Lei 13.709/2018), com finalidade, necessidade e minimização: sem nome, data de nascimento ou número de notificação. O titular pode pedir confirmação do tratamento, acesso, correção, eliminação e revisão de decisão automatizada.",
    "A base legal específica depende da instituição controladora e deve ser definida por ela.",
  ]);
  bloco("Encarregado", [
    "Canal do encarregado: a definir pela equipe. Enquanto isso, as solicitações seguem pelo pedido de revisão humana descrito acima.",
  ]);
}
sair();
