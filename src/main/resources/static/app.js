/* ============================================================
   AniListAI — frontend em JavaScript puro (sem dependências)
   Todo texto vindo da API é inserido via textContent (nunca innerHTML).
   ============================================================ */
(function () {
  'use strict';

  // ---------- Configuração ----------
  const TARGET = 4;           // quantidade sugerida
  const MAX_SELECTION = 10;   // limite máximo
  const MIN_QUERY = 3;        // mínimo de caracteres exigido pelo MAL
  const STORAGE_KEY = 'anilistai.selection.v1';
  const PROFILE_KEY = 'anilistai.profile.v1';
  const MAL_USERNAME = /^[A-Za-z0-9_-]{2,16}$/; // formato de usuário aceito pelo MAL

  const DEMO_LABELS = {
    SHONEN: 'Shonen',
    SEINEN: 'Seinen',
    SHOUJO: 'Shoujo',
    JOSEI: 'Josei'
  };

  // ---------- Elementos ----------
  const $ = (id) => document.getElementById(id);
  const els = {
    searchForm: $('search-form'),
    searchInput: $('search-input'),
    searchLimit: $('search-limit'),
    searchBtn: $('search-btn'),
    searchStatus: $('search-status'),
    searchResults: $('search-results'),
    selectionList: $('selection-list'),
    selectionEmpty: $('selection-empty'),
    selectionCount: $('selection-count'),
    selectionMsg: $('selection-msg'),
    selectionProgress: $('selection-progress'),
    selectionBar: $('selection-bar'),
    generateBtn: $('generate-btn'),
    clearBtn: $('clear-btn'),
    recsStatus: $('recs-status'),
    recsEmpty: $('recs-empty'),
    recsList: $('recs-list'),
    profileForm: $('profile-form'),
    profileInput: $('profile-input'),
    profileScore: $('profile-score'),
    profileBtn: $('profile-btn'),
    profileStatus: $('profile-status')
  };

  // ---------- Estado ----------
  let selection = loadSelection();
  let lastResults = [];
  let generating = false;

  // ---------- Utilitários ----------

  /** Cria um elemento com classe e texto opcionais (texto sempre via textContent). */
  function el(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined && text !== null) node.textContent = String(text);
    return node;
  }

  /** Aceita apenas URLs http(s) para imagens. */
  function safeImageUrl(url) {
    if (typeof url !== 'string' || !url) return null;
    try {
      const u = new URL(url, window.location.href);
      return u.protocol === 'http:' || u.protocol === 'https:' ? u.href : null;
    } catch (_) {
      return null;
    }
  }

  function formatEps(n) {
    const num = Number(n);
    if (!num || num <= 0 || !Number.isFinite(num)) return '? eps';
    return num === 1 ? '1 ep' : num + ' eps';
  }

  /** Cria o selo de demografia (ou "Sem demografia" quando nulo/desconhecido). */
  function demographyBadge(demo) {
    const key = typeof demo === 'string' ? demo.toUpperCase() : null;
    if (key && DEMO_LABELS[key]) {
      return el('span', 'badge badge-' + key.toLowerCase(), DEMO_LABELS[key]);
    }
    return el('span', 'badge badge-none', 'Sem demografia');
  }

  /** Cria a capa (imagem ou placeholder). */
  function cover(className, url, alt) {
    const wrap = el('div', className);
    const safe = safeImageUrl(url);
    if (safe) {
      const img = document.createElement('img');
      img.src = safe;
      img.alt = alt || '';
      img.loading = 'lazy';
      img.decoding = 'async';
      img.referrerPolicy = 'no-referrer';
      // Se a imagem falhar, volta ao placeholder
      img.addEventListener('error', () => {
        wrap.textContent = '';
        wrap.append(placeholderIcon());
      });
      wrap.append(img);
    } else {
      wrap.append(placeholderIcon());
    }
    return wrap;
  }

  function placeholderIcon() {
    const span = el('span', null, '🎬');
    span.setAttribute('aria-hidden', 'true');
    return span;
  }

  /** Define uma mensagem de status (info, loading ou erro). */
  function setStatus(target, type, message) {
    target.textContent = '';
    target.className = 'status';
    if (!type) return;
    target.classList.add(type === 'error' ? 'error' : 'info');
    if (type === 'loading') {
      const sp = el('span', 'spinner');
      sp.setAttribute('aria-hidden', 'true');
      target.append(sp);
    }
    target.append(el('span', null, message));
    // Erros usam role=alert para leitura imediata
    target.setAttribute('role', type === 'error' ? 'alert' : 'status');
  }

  /** Extrai uma mensagem de erro amigável a partir de uma resposta não-2xx. */
  async function friendlyError(res, fallback) {
    let detail = '';
    try {
      const ct = res.headers.get('content-type') || '';
      if (ct.includes('application/json')) {
        const body = await res.json();
        detail = body && (body.message || body.error || body.detail) || '';
      }
    } catch (_) { /* ignora */ }

    let base;
    if (res.status === 400) base = 'Requisição inválida.';
    else if (res.status === 404) base = 'Nada encontrado.';
    else if (res.status === 429) base = 'Muitas requisições. Aguarde um pouco e tente novamente.';
    else if (res.status >= 500) base = fallback + ' O servidor encontrou um problema, tente novamente em instantes.';
    else base = fallback;

    return detail && typeof detail === 'string' ? base + ' (' + detail + ')' : base;
  }

  // ---------- Persistência ----------
  function loadSelection() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      const data = raw ? JSON.parse(raw) : [];
      if (!Array.isArray(data)) return [];
      // Sanitiza e remove duplicados
      const seen = new Set();
      return data
        .filter((a) => a && a.malId != null && typeof a.name === 'string')
        .filter((a) => (seen.has(a.malId) ? false : seen.add(a.malId)))
        .slice(0, MAX_SELECTION);
    } catch (_) {
      return [];
    }
  }

  function saveSelection() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(selection));
    } catch (_) { /* localStorage indisponível: segue sem persistir */ }
  }

  // ---------- Busca ----------
  async function search(event) {
    event.preventDefault();
    const name = els.searchInput.value.trim();
    const limit = els.searchLimit.value;

    if (name.length < MIN_QUERY) {
      setStatus(els.searchStatus, 'error', 'Digite pelo menos ' + MIN_QUERY + ' caracteres para buscar.');
      els.searchInput.focus();
      return;
    }

    els.searchBtn.disabled = true;
    els.searchInput.setAttribute('aria-busy', 'true');
    setStatus(els.searchStatus, 'loading', 'Buscando "' + name + '" no MyAnimeList...');
    els.searchResults.textContent = '';

    try {
      const url = '/mal/search?name=' + encodeURIComponent(name) + '&limit=' + encodeURIComponent(limit);
      const res = await fetch(url, { headers: { Accept: 'application/json' } });
      if (!res.ok) throw new Error(await friendlyError(res, 'Não foi possível buscar animes.'));

      const data = await res.json();
      lastResults = Array.isArray(data) ? data : [];

      if (lastResults.length === 0) {
        setStatus(els.searchStatus, 'info', 'Nenhum anime encontrado para "' + name + '".');
      } else {
        setStatus(els.searchStatus, 'info',
          lastResults.length + (lastResults.length === 1 ? ' resultado encontrado.' : ' resultados encontrados.'));
      }
      renderResults();
    } catch (err) {
      lastResults = [];
      renderResults();
      const msg = err instanceof TypeError
        ? 'Falha de conexão com o servidor. Verifique se ele está em execução.'
        : (err.message || 'Erro inesperado ao buscar animes.');
      setStatus(els.searchStatus, 'error', msg);
    } finally {
      els.searchBtn.disabled = false;
      els.searchInput.removeAttribute('aria-busy');
    }
  }

  function renderResults() {
    els.searchResults.textContent = '';
    const selectedIds = new Set(selection.map((a) => a.malId));
    const full = selection.length >= MAX_SELECTION;

    lastResults.forEach((anime) => {
      const li = el('li', 'card');
      li.append(cover('card-cover', anime.imageUrl, 'Capa de ' + (anime.name || 'anime')));

      const body = el('div', 'card-body');
      body.append(el('h3', 'card-title', anime.name || 'Sem nome'));

      const meta = el('div', 'card-meta');
      meta.append(el('span', 'eps', formatEps(anime.quantityEp)), demographyBadge(anime.demography));
      body.append(meta);

      const already = selectedIds.has(anime.malId);
      const btn = el('button', 'btn btn-sm ' + (already ? 'btn-ghost' : 'btn-primary'));
      btn.type = 'button';
      if (already) {
        btn.textContent = '✓ Adicionado';
        btn.disabled = true;
      } else if (full) {
        btn.textContent = 'Limite atingido';
        btn.disabled = true;
      } else {
        btn.textContent = 'Adicionar';
        btn.setAttribute('aria-label', 'Adicionar ' + (anime.name || 'anime') + ' à seleção');
        btn.addEventListener('click', () => addAnime(anime));
      }
      body.append(btn);

      li.append(body);
      els.searchResults.append(li);
    });
  }

  // ---------- Seleção ----------
  function addAnime(anime) {
    if (selection.length >= MAX_SELECTION) return;
    if (selection.some((a) => a.malId === anime.malId)) return;
    selection.push({
      malId: anime.malId,
      name: anime.name,
      quantityEp: anime.quantityEp ?? null,
      demography: anime.demography ?? null,
      imageUrl: anime.imageUrl ?? null
    });
    saveSelection();
    renderSelection();
    renderResults();
  }

  function removeAnime(malId) {
    selection = selection.filter((a) => a.malId !== malId);
    saveSelection();
    renderSelection();
    renderResults();
  }

  function clearSelection() {
    selection = [];
    saveSelection();
    renderSelection();
    renderResults();
  }

  function renderSelection() {
    els.selectionList.textContent = '';
    const n = selection.length;

    selection.forEach((anime) => {
      const li = el('li', 'selection-item');
      li.append(cover('selection-thumb', anime.imageUrl, ''));

      const info = el('div', 'selection-info');
      info.append(el('p', 'selection-name', anime.name));
      info.lastChild.title = anime.name;
      const meta = el('div', 'card-meta');
      meta.append(el('span', 'eps', formatEps(anime.quantityEp)), demographyBadge(anime.demography));
      info.append(meta);
      li.append(info);

      const rm = el('button', 'btn-icon', '✕');
      rm.type = 'button';
      rm.setAttribute('aria-label', 'Remover ' + anime.name + ' da seleção');
      rm.title = 'Remover';
      rm.addEventListener('click', () => removeAnime(anime.malId));
      li.append(rm);

      els.selectionList.append(li);
    });

    els.selectionEmpty.hidden = n > 0;

    // Contador "n/4" (passa a mostrar "n/10" se ultrapassar a meta sugerida)
    const shownTarget = n > TARGET ? MAX_SELECTION : TARGET;
    els.selectionCount.textContent = n + '/' + shownTarget;
    const pct = Math.min(100, (n / shownTarget) * 100);
    els.selectionBar.style.width = pct + '%';
    els.selectionProgress.setAttribute('aria-valuemax', String(shownTarget));
    els.selectionProgress.setAttribute('aria-valuenow', String(n));
    els.selectionProgress.classList.toggle('done', n >= TARGET);

    if (n === 0) els.selectionMsg.textContent = 'Sugerimos ' + TARGET + ' animes (máx. ' + MAX_SELECTION + ')';
    else if (n < TARGET) els.selectionMsg.textContent = 'Faltam ' + (TARGET - n) + ' para a meta sugerida';
    else if (n < MAX_SELECTION) els.selectionMsg.textContent = 'Pronto! Você pode adicionar até ' + MAX_SELECTION;
    else els.selectionMsg.textContent = 'Limite máximo atingido';

    els.generateBtn.disabled = n === 0 || generating;
    els.clearBtn.disabled = n === 0 || generating;
  }

  // ---------- Recomendações ----------

  /** Habilita/desabilita todos os botões que geram recomendações. */
  function updateBusy() {
    renderSelection();
    els.profileBtn.disabled = generating;
  }

  /**
   * Fluxo comum de geração: mostra o carregamento, faz a requisição e exibe o resultado.
   *
   * @param button   botão que disparou (mostra "Gerando..." enquanto espera)
   * @param request  função que faz o fetch e devolve a Response
   * @param messages textos específicos de cada origem:
   *   success(n), empty, noContent, errorSuffix e errorFor(res) (opcional, para status específicos)
   */
  async function runGeneration(button, request, messages) {
    if (generating) return;

    generating = true;
    const idleLabel = button.textContent.trim();
    button.textContent = 'Gerando...';
    button.setAttribute('aria-busy', 'true');
    updateBusy();
    setStatus(els.recsStatus, 'loading', 'Consultando a IA... isso pode levar alguns segundos.');
    els.recsEmpty.hidden = true;
    els.recsList.textContent = '';

    // Leva a área de recomendações para a tela
    els.recsStatus.scrollIntoView({ behavior: 'smooth', block: 'center' });

    try {
      const res = await request();

      // 204: não havia animes suficientes para gerar (ex.: nenhum com a nota mínima)
      if (res.status === 204) {
        setStatus(els.recsStatus, 'info', messages.noContent);
        els.recsEmpty.hidden = false;
        return;
      }
      if (!res.ok) {
        const specific = messages.errorFor && messages.errorFor(res);
        throw new Error(specific || await friendlyError(res, 'Não foi possível gerar recomendações.'));
      }

      const data = await res.json();
      const recs = data && Array.isArray(data.recommendations) ? data.recommendations : [];

      if (recs.length === 0) {
        setStatus(els.recsStatus, 'info', messages.empty);
        els.recsEmpty.hidden = false;
      } else {
        setStatus(els.recsStatus, 'info', messages.success(recs.length));
        renderRecommendations(recs);
      }
    } catch (err) {
      const msg = err instanceof TypeError
        ? 'Falha de conexão com o servidor. Verifique se ele está em execução.'
        : (err.message || 'Erro inesperado ao gerar recomendações.');
      setStatus(els.recsStatus, 'error', msg + (messages.errorSuffix || ''));
      els.recsEmpty.hidden = false;
    } finally {
      generating = false;
      button.textContent = idleLabel;
      button.removeAttribute('aria-busy');
      updateBusy();
    }
  }

  function recsCount(n) {
    return n + (n === 1 ? ' recomendação gerada' : ' recomendações geradas');
  }

  /** Recomendações a partir dos animes selecionados na busca. */
  function generate() {
    if (selection.length === 0) return;

    const payload = {
      animes: selection.map((a) => ({
        name: a.name,
        quantityEp: a.quantityEp ?? null,
        demography: a.demography ?? null
      }))
    };

    runGeneration(els.generateBtn,
      () => fetch('/generate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify(payload)
      }),
      {
        success: (n) => recsCount(n) + '.',
        empty: 'A IA não retornou recomendações. Tente novamente ou ajuste sua seleção.',
        noContent: 'A IA não retornou recomendações. Tente novamente ou ajuste sua seleção.',
        errorSuffix: ' Sua seleção foi mantida.'
      });
  }

  // ---------- Perfil do MAL ----------

  function profileFilter() {
    const checked = els.profileForm.querySelector('input[name="profile-filter"]:checked');
    return checked ? checked.value : 'all';
  }

  /** O seletor de nota só fica ativo com a opção "nota mínima". */
  function syncScoreSelect() {
    els.profileScore.disabled = profileFilter() !== 'score';
  }

  function loadProfile() {
    try {
      const data = JSON.parse(localStorage.getItem(PROFILE_KEY) || 'null');
      if (!data || typeof data !== 'object') return;
      if (typeof data.username === 'string') els.profileInput.value = data.username;
      const radio = els.profileForm.querySelector('input[name="profile-filter"][value="' +
        (data.filter === 'score' ? 'score' : 'all') + '"]');
      if (radio) radio.checked = true;
      if ([...els.profileScore.options].some((o) => o.value === String(data.minScore))) {
        els.profileScore.value = String(data.minScore);
      }
    } catch (_) { /* dados inválidos: usa os padrões */ }
    syncScoreSelect();
  }

  function saveProfile() {
    try {
      localStorage.setItem(PROFILE_KEY, JSON.stringify({
        username: els.profileInput.value.trim(),
        filter: profileFilter(),
        minScore: Number(els.profileScore.value)
      }));
    } catch (_) { /* localStorage indisponível: segue sem persistir */ }
  }

  /** Recomendações a partir da lista de um usuário do MAL (toda ou só acima de uma nota). */
  function generateFromProfile(event) {
    event.preventDefault();
    const username = els.profileInput.value.trim();

    if (!MAL_USERNAME.test(username)) {
      setStatus(els.profileStatus, 'error',
        'Informe um usuário do MAL válido (2 a 16 letras, números, "_" ou "-").');
      els.profileInput.focus();
      return;
    }
    setStatus(els.profileStatus, null);
    saveProfile();

    const minScore = profileFilter() === 'score' ? Number(els.profileScore.value) : null;
    const scoreText = minScore === 10 ? 'nota 10' : 'nota ' + minScore + ' ou mais';
    const url = '/generate/mal/' + encodeURIComponent(username) +
      (minScore ? '?minScore=' + encodeURIComponent(minScore) : '');

    runGeneration(els.profileBtn,
      () => fetch(url, { headers: { Accept: 'application/json' } }),
      {
        success: (n) => recsCount(n) + ' com base na lista de "' + username + '"' +
          (minScore ? ' (animes com ' + scoreText + ').' : ' (lista inteira).'),
        empty: 'A IA não retornou recomendações. Tente novamente.',
        noContent: minScore
          ? 'Nenhum anime da lista de "' + username + '" tem ' + scoreText + '. Tente uma nota menor.'
          : 'A lista de "' + username + '" está vazia.',
        errorFor: (res) => {
          if (res.status === 404) return 'Usuário "' + username + '" não encontrado no MyAnimeList.';
          if (res.status === 403) return 'A lista de "' + username + '" é privada. Ela precisa ser pública no MAL.';
          return null;
        }
      });
  }

  function renderRecommendations(recs) {
    els.recsList.textContent = '';
    const covers = [];
    recs.forEach((rec) => {
      const name = (rec && rec.name) || 'Sem nome';
      const li = el('li', 'rec');

      const coverEl = cover('rec-cover', null, '');
      li.append(coverEl);

      const body = el('div', 'rec-body');
      const header = el('div', 'rec-header');
      header.append(el('h3', 'rec-title', name), demographyBadge(rec && rec.demography));
      body.append(header);
      body.append(el('p', 'rec-reason', (rec && rec.reason) || 'Sem justificativa.'));
      li.append(body);

      els.recsList.append(li);

      covers.push({ name, coverEl });
    });

    // Extra: busca as capas no MAL (em caso de erro, mantém o placeholder)
    loadRecCovers(covers);
  }

  async function loadRecCover(name, container) {
    if (!name || name.length < MIN_QUERY) return;
    try {
      const res = await fetch('/mal/search?name=' + encodeURIComponent(name) + '&limit=1',
        { headers: { Accept: 'application/json' } });
      if (!res.ok) return;
      const data = await res.json();
      const first = Array.isArray(data) ? data[0] : null;
      const url = first && safeImageUrl(first.imageUrl);
      if (!url) return;

      // A imagem precisa estar no DOM para carregar: com loading="lazy", uma <img>
      // fora do documento nunca é baixada. Reaproveita cover(), que já volta ao
      // placeholder se a imagem falhar.
      const fresh = cover(container.className, url, 'Capa de ' + name);
      container.replaceWith(fresh);
    } catch (err) {
      // Mantém o placeholder; registra no console para facilitar a depuração
      console.warn('Não foi possível carregar a capa de', name, err);
    }
  }

  /** Busca as capas uma de cada vez, para não disparar várias requisições simultâneas ao MAL. */
  async function loadRecCovers(items) {
    for (const { name, coverEl } of items) {
      await loadRecCover(name, coverEl);
    }
  }

  // ---------- Eventos ----------
  els.searchForm.addEventListener('submit', search);
  els.generateBtn.addEventListener('click', generate);
  els.profileForm.addEventListener('submit', generateFromProfile);
  els.profileForm.addEventListener('change', (e) => {
    if (e.target && e.target.name === 'profile-filter') syncScoreSelect();
  });
  els.clearBtn.addEventListener('click', () => {
    if (window.confirm('Remover todos os animes da seleção?')) clearSelection();
  });

  // Mantém várias abas sincronizadas
  window.addEventListener('storage', (e) => {
    if (e.key === STORAGE_KEY) {
      selection = loadSelection();
      renderSelection();
      renderResults();
    }
  });

  // ---------- Inicialização ----------
  renderSelection();
  loadProfile();
})();
