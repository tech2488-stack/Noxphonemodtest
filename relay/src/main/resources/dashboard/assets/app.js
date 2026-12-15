// NoxPhone+ moderation dashboard. Vanilla JS, no build step.
// Player-supplied text is only ever inserted as text nodes (see h() and setText()).
'use strict';

(() => {
  // ---------------------------------------------------------------- constants

  const REASONS = {
    spam: 'Spam',
    nudity: 'Nudity or sexual content',
    hate: 'Hate speech or symbols',
    harassment: 'Bullying or harassment',
    violence: 'Violence or threats',
    self_harm: 'Suicide or self-harm',
    scam: 'Scam or fraud',
    other: 'Something else',
  };
  const KINDS = { post: 'Post', story: 'Story', comment: 'Comment' };
  const STATUSES = { open: 'Open', approved: 'Taken down', rejected: 'False report', dismissed: 'Kept up' };
  const ACTIONS = {
    approve: 'Take down', reject: 'False report', dismiss: 'Keep up', hide: 'Hide', restore: 'Restore',
    delete: 'Delete', ban: 'Ban', unban: 'Unban', 'auto-hide': 'Auto-hide',
  };
  const DECISIONS = {
    approve: { done: 'Taken down', tone: 'ok' },
    reject: { done: 'Marked as a false report', tone: 'ok' },
    dismiss: { done: 'Kept up', tone: 'ok' },
  };
  const QUEUE_REFRESH_MS = 30000;
  const POSTS_PAGE = 50;
  const LOG_PAGE = 200;
  const LOG_MAX = 1000;

  const state = {
    me: null,
    csrf: '',
    maxRep: 50,
    threshold: 100,
    tab: 'review',
    queue: { items: [], loaded: false, loading: false, seq: 0, at: 0 },
    posts: { items: [], next: null, q: '', filter: 'all', loading: false, seq: 0, loaded: false },
    players: { items: [], q: '', sort: 'rep', loading: false, seq: 0, loaded: false },
    log: { entries: [], limit: LOG_PAGE, loading: false, seq: 0, loaded: false },
    detail: { id: null, seq: 0, data: null },
    busyKeys: new Set(),
  };

  // ---------------------------------------------------------------- DOM helpers

  const $ = (id) => document.getElementById(id);

  // Element properties set directly instead of via setAttribute.
  const PROPS = new Set(['hidden', 'disabled', 'value', 'checked', 'selected', 'tabIndex']);

  /** Builds an element. Children that aren't Nodes become text nodes, never HTML. */
  function h(tag, props, ...kids) {
    const el = document.createElement(tag);
    if (props) {
      for (const [k, v] of Object.entries(props)) {
        if (v === undefined || v === null || v === false) continue;
        if (k === 'class') el.className = v;
        else if (k === 'dataset') Object.assign(el.dataset, v);
        else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2), v);
        else if (PROPS.has(k)) el[k] = v;
        else if (k === 'style' || k.startsWith('on')) throw new Error('refused attribute ' + k);
        else el.setAttribute(k, v === true ? '' : String(v));
      }
    }
    append(el, kids);
    return el;
  }

  function append(el, kids) {
    for (const kid of kids.flat(Infinity)) {
      if (kid === undefined || kid === null || kid === false) continue;
      el.append(kid instanceof Node ? kid : document.createTextNode(String(kid)));
    }
    return el;
  }

  function setText(el, value) {
    el.textContent = value == null ? '' : String(value);
  }

  const enc = encodeURIComponent;
  const plural = (n, one, many) => `${n} ${n === 1 ? one : (many || one + 's')}`;
  const num = (n) => (typeof n === 'number' && isFinite(n) ? n : 0);

  // ---------------------------------------------------------------- time

  const exactFmt = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'medium' });
  const dayFmt = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' });

  function exactTime(ts) {
    return exactFmt.format(new Date(ts));
  }

  function relTime(ts) {
    const s = Math.round((Date.now() - ts) / 1000);
    if (s < 45) return 'just now';
    const m = Math.round(s / 60);
    if (m < 60) return `${m} min ago`;
    const hr = Math.round(m / 60);
    if (hr < 24) return `${hr} h ago`;
    const d = Math.round(hr / 24);
    if (d < 30) return `${d} d ago`;
    return dayFmt.format(new Date(ts));
  }

  /** Relative time with the exact time on hover. */
  function timeEl(ts) {
    if (!ts) return h('span', { class: 'muted' }, '—');
    return h('time', { datetime: new Date(ts).toISOString(), title: exactTime(ts) }, relTime(ts));
  }

  // ---------------------------------------------------------------- API

  class ApiError extends Error {
    constructor(message, status) {
      super(message);
      this.status = status;
    }
  }

  const ERROR_TEXT = {
    csrf: 'Your session security token is out of date. Reload the page and try again.',
    login: 'You were signed out.',
  };

  let leaving = false;
  function toLogin() {
    if (leaving) return;
    leaving = true;
    window.location.href = '/';
  }

  /** GET when body is undefined, otherwise POST JSON with the CSRF header. Any 401 goes to the login page. */
  async function api(path, body) {
    const opts = { credentials: 'same-origin', cache: 'no-store', headers: { Accept: 'application/json' } };
    if (body !== undefined) {
      opts.method = 'POST';
      opts.headers['Content-Type'] = 'application/json';
      opts.headers['X-CSRF-Token'] = state.csrf;
      opts.body = JSON.stringify(body);
    }
    let res;
    try {
      res = await fetch(path, opts);
    } catch (e) {
      throw new ApiError("Can't reach the relay. Check your connection and try again.", 0);
    }
    if (res.status === 401) {
      toLogin();
      throw new ApiError(ERROR_TEXT.login, 401);
    }
    let data = null;
    try {
      data = await res.json();
    } catch (e) {
      data = null;
    }
    if (!res.ok) {
      const code = data && typeof data.error === 'string' ? data.error : '';
      let msg = ERROR_TEXT[code] || code || `The relay answered ${res.status}.`;
      if (res.status === 409 && !code) msg = 'That item was already decided.';
      throw new ApiError(msg, res.status);
    }
    if (data === null || typeof data !== 'object') throw new ApiError('The relay sent an unexpected answer.', res.status);
    return data;
  }

  function query(params) {
    const q = new URLSearchParams();
    for (const [k, v] of Object.entries(params)) {
      if (v !== undefined && v !== null && v !== '') q.set(k, String(v));
    }
    const s = q.toString();
    return s ? '?' + s : '';
  }

  const errText = (e) => (e && e.message) || 'Something went wrong.';

  // ---------------------------------------------------------------- shared widgets

  function badge(label, tone, title) {
    return h('span', { class: 'badge' + (tone ? ' badge-' + tone : ''), title }, label);
  }

  function hiddenBadge(hidden) {
    if (hidden === 'auto') return badge('Hidden (auto)', 'warn', 'Hidden automatically by the report threshold');
    if (hidden === 'removed') return badge('Removed', 'danger', 'Hidden by a moderator');
    if (hidden) return badge('Hidden', 'warn');
    return null;
  }

  function personName(p) {
    if (p && p.name) return p.name;
    if (p && p.uuid) return p.uuid.slice(0, 8);
    return 'Unknown player';
  }

  function repChip(rep) {
    const r = num(rep);
    return h('span', { class: 'rep' + (r >= state.maxRep ? ' rep-max' : r === 0 ? ' rep-zero' : ''), title: 'Reputation' },
      `rep ${r}/${state.maxRep}`);
  }

  function person(p, opts) {
    return h('span', { class: 'person' },
      h('span', { class: 'person-name', title: p && p.uuid ? p.uuid : undefined }, personName(p)),
      opts && opts.noRep ? null : repChip(p ? p.rep : 0));
  }

  /** A bar in 5% steps (CSS classes p0..p100), so no inline styles are needed. */
  function bar(value, max, label, tone) {
    const v = num(value);
    let pct = 0;
    if (max > 0 && v > 0) pct = Math.min(100, Math.max(5, Math.round((v / max) * 20) * 5));
    return h('span', {
      class: 'bar' + (tone ? ' bar-' + tone : ''), role: 'meter', 'aria-label': label,
      'aria-valuemin': 0, 'aria-valuemax': max, 'aria-valuenow': Math.min(v, max), 'aria-valuetext': `${v} of ${max}`,
    }, h('span', { class: 'bar-fill p' + pct }));
  }

  function pic(postId, k, opts) {
    const o = opts || {};
    const src = `/img/${enc(postId)}/${k}`;
    const img = h('img', { src, alt: o.alt || '', loading: 'lazy', decoding: 'async' });
    const wrap = o.link
      ? h('a', { class: 'media ' + (o.cls || ''), href: src, target: '_blank', rel: 'noopener noreferrer', title: 'Open full picture' }, img)
      : h('span', { class: 'media ' + (o.cls || '') }, img);
    img.addEventListener('error', () => {
      wrap.classList.add('media-missing');
      if (o.link) {
        wrap.removeAttribute('href');
        wrap.removeAttribute('title');
      }
      img.replaceWith(h('span', { class: 'media-missing-text' }, 'Picture unavailable'));
    }, { once: true });
    if (o.video) wrap.append(h('span', { class: 'media-badge' }, 'Video'));
    return wrap;
  }

  function noPic(cls, label) {
    return h('span', { class: 'media media-missing ' + (cls || '') }, h('span', { class: 'media-missing-text' }, label || 'No picture'));
  }

  /** Every picture of a post (video posts: the cover only, with a video badge). */
  function gallery(postId, pics, video, cls, who) {
    const n = Math.max(0, Math.floor(num(pics)));
    if (!postId || n === 0) return [noPic(cls)];
    if (video) return [pic(postId, 0, { video: true, cls, link: true, alt: `Video cover by ${who}` })];
    const out = [];
    for (let k = 0; k < Math.min(n, 20); k++) {
      out.push(pic(postId, k, { cls, link: true, alt: `Picture ${k + 1} of ${n} by ${who}` }));
    }
    return out;
  }

  function stateBox(kind, msg, retry) {
    const box = h('div', { class: 'state state-' + kind, role: kind === 'error' ? 'alert' : 'status' });
    if (kind === 'loading') box.append(h('span', { class: 'spinner', 'aria-hidden': 'true' }));
    box.append(h('p', null, msg));
    if (retry) box.append(h('button', { class: 'btn btn-sm', type: 'button', onclick: retry }, 'Try again'));
    return box;
  }

  function button(label, opts) {
    const o = opts || {};
    return h('button', {
      class: 'btn' + (o.tone ? ' btn-' + o.tone : '') + (o.sm ? ' btn-sm' : ''), type: 'button', title: o.title,
      'aria-label': o.aria, dataset: o.act ? { act: o.act } : undefined, onclick: o.onclick, disabled: o.disabled,
    }, label);
  }

  /** Disables buttons in a container while a request runs. */
  async function busy(container, fn) {
    const btns = Array.from(container.querySelectorAll('button')).filter((b) => !b.disabled);
    btns.forEach((b) => { b.disabled = true; });
    container.setAttribute('aria-busy', 'true');
    try {
      return await fn();
    } finally {
      btns.forEach((b) => { if (b.isConnected) b.disabled = false; });
      container.removeAttribute('aria-busy');
    }
  }

  // ---------------------------------------------------------------- toasts

  function toast(msg, tone) {
    const t = h('div', { class: 'toast toast-' + (tone || 'ok'), role: tone === 'error' ? 'alert' : 'status' },
      h('span', { class: 'toast-text' }, msg),
      h('button', { class: 'toast-close', type: 'button', 'aria-label': 'Dismiss message', onclick: () => t.remove() }, '×'));
    $('toasts').append(t);
    setTimeout(() => t.remove(), tone === 'error' ? 10000 : 5000);
  }

  // ---------------------------------------------------------------- confirm dialog

  let confirmResolve = null;

  /** Resolves true when the moderator confirms. body is a string or an array of strings/nodes. */
  function confirmBox(title, body, okLabel, tone) {
    const dlg = $('confirm');
    if (confirmResolve) { confirmResolve(false); confirmResolve = null; }
    setText($('confirm-title'), title);
    const b = $('confirm-body');
    b.replaceChildren();
    for (const para of [].concat(body)) append(b, [para instanceof Node ? para : h('p', null, para)]);
    const ok = $('confirm-ok');
    setText(ok, okLabel);
    ok.className = 'btn btn-' + (tone || 'danger');
    dlg.returnValue = '';
    return new Promise((resolve) => {
      confirmResolve = resolve;
      dlg.showModal();
      $('confirm-cancel').focus();
    });
  }

  function initConfirm() {
    const dlg = $('confirm');
    dlg.addEventListener('close', () => {
      if (confirmResolve) {
        const r = confirmResolve;
        confirmResolve = null;
        r(dlg.returnValue === 'ok');
      }
    });
  }

  // ---------------------------------------------------------------- header, stats

  async function loadMe() {
    const me = await api('/api/me');
    state.me = me;
    state.csrf = typeof me.csrf === 'string' ? me.csrf : '';
    const el = $('me-name');
    setText(el, me.name || 'Moderator');
    if (me.id) el.title = 'Discord ID ' + me.id;
  }

  async function logout() {
    const btn = $('logout');
    btn.disabled = true;
    try {
      await api('/auth/logout', {});
    } catch (e) {
      // Go to the start page either way; a dead session shows the login page.
    }
    leaving = true;
    window.location.href = '/';
  }

  const STAT_DEFS = [
    ['open', 'Open reports', 'Items with open reports'],
    ['escalated', 'Escalated', 'Auto-hidden by the reputation threshold, waiting for review'],
    ['hidden', 'Hidden posts', 'Posts hidden automatically or by a moderator'],
    ['posts', 'Posts', 'All posts and stories'],
    ['players', 'Players', 'Players known to the relay'],
    ['threshold', 'Hide threshold', 'Total reporter reputation that hides an item automatically'],
  ];

  async function loadStats() {
    const box = $('stats');
    try {
      const s = await api('/api/stats');
      if (num(s.maxRep) > 0) state.maxRep = s.maxRep;
      if (num(s.threshold) > 0) state.threshold = s.threshold;
      box.replaceChildren(...STAT_DEFS.map(([k, label, title]) => {
        const v = num(s[k]);
        const hot = (k === 'escalated' && v > 0) ? ' stat-hot' : (k === 'open' && v > 0) ? ' stat-warm' : '';
        return h('div', { class: 'stat' + hot, title },
          h('span', { class: 'stat-value' }, k === 'threshold' ? `${v} rep` : v.toLocaleString()),
          h('span', { class: 'stat-label' }, label));
      }));
      const count = $('count-review');
      count.hidden = num(s.open) === 0;
      setText(count, num(s.open));
      count.setAttribute('aria-label', plural(num(s.open), 'open item'));
    } catch (e) {
      if (e.status === 401) return;
      box.replaceChildren(h('p', { class: 'stats-error', role: 'alert' }, "Couldn't load the overview: " + errText(e)));
    } finally {
      box.removeAttribute('aria-busy');
    }
  }

  // ---------------------------------------------------------------- tabs

  const TABS = ['review', 'posts', 'players', 'log'];

  function showTab(name, focus) {
    if (!TABS.includes(name)) name = 'review';
    state.tab = name;
    for (const t of TABS) {
      const tab = $('tab-' + t);
      const on = t === name;
      tab.setAttribute('aria-selected', on ? 'true' : 'false');
      tab.tabIndex = on ? 0 : -1;
      $('panel-' + t).hidden = !on;
    }
    if (focus) $('tab-' + name).focus();
    if (window.location.hash !== '#' + name) history.replaceState(null, '', '#' + name);
    if (name === 'review' && Date.now() - state.queue.at > 5000) loadQueue({ quiet: state.queue.loaded });
    if (name === 'posts' && !state.posts.loaded) loadPosts(true);
    if (name === 'players' && !state.players.loaded) loadPlayers();
    if (name === 'log') loadLog(!state.log.loaded);
  }

  function initTabs() {
    const list = document.querySelector('.tabs');
    list.addEventListener('click', (e) => {
      const tab = e.target.closest('[role="tab"]');
      if (tab) showTab(tab.dataset.tab, false);
    });
    list.addEventListener('keydown', (e) => {
      const i = TABS.indexOf(state.tab);
      let next = null;
      if (e.key === 'ArrowRight') next = TABS[(i + 1) % TABS.length];
      else if (e.key === 'ArrowLeft') next = TABS[(i + TABS.length - 1) % TABS.length];
      else if (e.key === 'Home') next = TABS[0];
      else if (e.key === 'End') next = TABS[TABS.length - 1];
      if (next) {
        e.preventDefault();
        showTab(next, true);
      }
    });
    window.addEventListener('hashchange', () => showTab(window.location.hash.slice(1), false));
  }

  // ---------------------------------------------------------------- review queue

  function rememberFocus(container) {
    const a = document.activeElement;
    if (!a || !container.contains(a)) return null;
    const card = a.closest('[data-key]');
    return card ? { key: card.dataset.key, act: a.dataset ? a.dataset.act : undefined } : null;
  }

  function restoreFocus(container, f) {
    if (!f) return;
    for (const card of container.querySelectorAll('[data-key]')) {
      if (card.dataset.key !== f.key) continue;
      let target = null;
      if (f.act) target = Array.from(card.querySelectorAll('[data-act]')).find((b) => b.dataset.act === f.act);
      (target || card).focus();
      return;
    }
  }

  async function loadQueue(opts) {
    const o = opts || {};
    const q = state.queue;
    const list = $('queue-list');
    const notice = $('queue-notice');
    if (q.loading) return;
    if (o.quiet && state.busyKeys.size > 0) return; // don't redraw under a running action
    q.loading = true;
    const seq = ++q.seq;
    if (!o.quiet || !q.loaded) list.replaceChildren(stateBox('loading', 'Loading the review queue…'));
    list.setAttribute('aria-busy', 'true');
    try {
      const data = await api('/api/queue');
      if (seq !== q.seq) return;
      const items = Array.isArray(data.items) ? data.items : [];
      // The relay sorts already; keep escalated items first regardless.
      q.items = items.filter((i) => i.escalated).concat(items.filter((i) => !i.escalated));
      q.loaded = true;
      q.at = Date.now();
      notice.hidden = true;
      const focus = rememberFocus(list);
      renderQueue();
      restoreFocus(list, focus);
      setText($('queue-updated'), 'Updated ' + new Date(q.at).toLocaleTimeString());
    } catch (e) {
      if (e.status === 401) return;
      q.at = Date.now();
      if (q.loaded && o.quiet) {
        setText(notice, "Couldn't refresh the queue: " + errText(e));
        notice.hidden = false;
      } else {
        list.replaceChildren(stateBox('error', "Couldn't load the review queue: " + errText(e), () => loadQueue()));
      }
    } finally {
      q.loading = false;
      list.removeAttribute('aria-busy');
    }
  }

  function renderQueue() {
    const list = $('queue-list');
    const items = state.queue.items;
    if (items.length === 0) {
      list.replaceChildren(stateBox('empty', 'Nothing to review. New reports show up here.'));
      return;
    }
    list.replaceChildren(...items.map(queueCard));
  }

  function queueCard(item) {
    const reports = Array.isArray(item.reports) ? item.reports : [];
    const kind = KINDS[item.kind] || 'Item';
    const who = personName(item.author);
    const weight = num(item.weight);
    const threshold = num(item.threshold) || state.threshold;
    const over = weight >= threshold;

    const badges = h('div', { class: 'badges' },
      item.escalated ? badge('Auto-hidden - review ASAP', 'alert') : null,
      badge(kind, item.kind === 'story' ? 'story' : item.kind === 'comment' ? 'comment' : 'kind'),
      item.video ? badge('Video', 'kind') : null,
      hiddenBadge(item.hidden),
      item.authorDeleted ? badge('Deleted by author', 'muted', 'Kept as evidence until a moderator decides') : null,
      item.exists === false ? badge('Gone', 'muted', 'The item no longer exists; text is from the report snapshot') : null);

    const media = h('div', { class: 'qcard-media' },
      item.kind === 'comment' ? h('span', { class: 'media-caption' }, 'Post the comment is on') : null,
      gallery(item.postId, item.pics, item.video, 'media-lg', who));

    const textLabel = item.kind === 'comment' ? 'Comment' : 'Caption';
    const text = item.text ? h('p', { class: 'quote' }, item.text) : h('p', { class: 'quote quote-empty' }, item.kind === 'comment' ? 'Empty comment' : 'No caption');

    const weightBox = h('div', { class: 'weight' },
      h('div', { class: 'weight-head' },
        h('span', null, 'Report weight'),
        h('strong', { class: over ? 'weight-over' : '' }, `${weight} / ${threshold}`),
        h('span', { class: 'muted small' }, over ? 'At or over the hide threshold' : `${threshold - weight} more to auto-hide`)),
      bar(weight, threshold, 'Report weight against the hide threshold', over ? 'danger' : weight >= threshold / 2 ? 'warn' : 'accent'));

    const reportList = h('ol', { class: 'reports' }, reports.map((r) => h('li', { class: 'report' },
      h('div', { class: 'report-head' },
        person(r.by),
        h('span', { class: 'report-weight', title: "Reporter's reputation when they reported" }, `weight ${num(r.weight)}`),
        h('span', { class: 'spacer' }),
        timeEl(r.ts)),
      h('div', { class: 'report-reason' }, badge(REASONS[r.reason] || REASONS.other, 'reason')),
      r.note ? h('p', { class: 'report-note' }, r.note) : null)));

    const errorBox = h('p', { class: 'notice notice-error card-error', role: 'alert', hidden: true });

    const card = h('article', {
      class: 'card qcard' + (item.escalated ? ' escalated' : ''), tabIndex: -1, dataset: { key: item.key },
      'aria-label': `${kind} by ${who}${item.escalated ? ', auto-hidden' : ''}`,
    });

    const actions = h('div', { class: 'actions' },
      button('Take down', { tone: 'danger', act: 'approve', title: 'Hide it for good. Every reporter gains 1 reputation.', onclick: () => decide(item, 'approve', card, errorBox) }),
      button('False report', { tone: 'warn', act: 'reject', title: "Restore it. Every reporter's reputation resets to 0.", onclick: () => decide(item, 'reject', card, errorBox) }),
      button('Keep up', { act: 'dismiss', title: "Restore it. Reputation doesn't change.", onclick: () => decide(item, 'dismiss', card, errorBox) }),
      h('span', { class: 'spacer' }),
      item.postId ? button('Open post', { tone: 'ghost', act: 'open', onclick: () => openPost(item.postId) }) : null);

    append(card, [
      h('div', { class: 'qcard-top' }, badges, h('span', { class: 'muted small' }, 'First report ', timeEl(item.firstTs))),
      h('div', { class: 'qcard-grid' },
        media,
        h('div', { class: 'qcard-body' },
          h('div', { class: 'qcard-author' }, h('span', { class: 'muted small' }, 'Author'), person(item.author)),
          h('div', { class: 'qcard-text' }, h('span', { class: 'muted small' }, textLabel), text),
          weightBox,
          h('h3', { class: 'reports-title' }, plural(reports.length, 'open report')),
          reportList)),
      errorBox,
      actions,
    ]);
    return card;
  }

  async function decide(item, decision, card, errorBox) {
    if (decision === 'reject') {
      const names = (item.reports || []).map((r) => personName(r.by));
      const ok = await confirmBox('Mark as a false report?', [
        "Every reporter's reputation resets to 0. Use this for reports made in bad faith; use Keep up for honest mistakes.",
        names.length ? 'Reporters: ' + names.join(', ') : null,
        item.hidden === 'auto' ? 'The item will be restored.' : null,
      ].filter(Boolean), 'False report', 'warn');
      if (!ok) return;
    }
    errorBox.hidden = true;
    state.busyKeys.add(item.key);
    let result = null;
    try {
      result = await busy(card, () => api('/api/decide', { key: item.key, decision }));
    } catch (e) {
      if (e.status === 401) return;
      setText(errorBox, errText(e));
      errorBox.hidden = false;
      toast(errText(e), 'error');
      if (e.status !== 409) return;
    } finally {
      state.busyKeys.delete(item.key);
    }
    if (result) {
      const n = num(result.affected);
      toast(`${DECISIONS[decision].done}: ${KINDS[item.kind] || 'item'} by ${personName(item.author)} (${plural(n, 'report')} decided)`, 'ok');
    }
    await loadQueue({ quiet: true });
    loadStats();
  }

  // ---------------------------------------------------------------- posts

  async function loadPosts(reset) {
    const p = state.posts;
    const list = $('posts-list');
    const more = $('posts-more');
    if (reset) {
      p.items = [];
      p.next = null;
    } else if (p.loading) {
      return;
    }
    const seq = ++p.seq;
    p.loading = true;
    if (reset) list.replaceChildren(stateBox('loading', 'Loading posts…'));
    more.disabled = true;
    setText(more, reset ? 'Load more' : 'Loading…');
    list.setAttribute('aria-busy', 'true');
    try {
      const data = await api('/api/posts' + query({ limit: POSTS_PAGE, q: p.q, filter: p.filter, before: reset ? null : p.next }));
      if (seq !== p.seq) return;
      const posts = Array.isArray(data.posts) ? data.posts : [];
      p.next = typeof data.next === 'number' ? data.next : null;
      p.loaded = true;
      if (reset) {
        p.items = posts;
        renderPosts();
      } else {
        p.items = p.items.concat(posts);
        const ul = list.querySelector('ul');
        if (ul) {
          append(ul, posts.map(postRow));
        } else {
          renderPosts();
        }
      }
    } catch (e) {
      if (seq !== p.seq || e.status === 401) return;
      if (reset || p.items.length === 0) {
        list.replaceChildren(stateBox('error', "Couldn't load posts: " + errText(e), () => loadPosts(true)));
      } else {
        toast("Couldn't load more posts: " + errText(e), 'error');
      }
    } finally {
      if (seq === p.seq) {
        p.loading = false;
        list.removeAttribute('aria-busy');
        more.hidden = p.next === null;
        more.disabled = false;
        setText(more, 'Load more');
      }
    }
  }

  function renderPosts() {
    const p = state.posts;
    const list = $('posts-list');
    if (p.items.length === 0) {
      const msg = p.q ? 'No posts match your search.' : p.filter === 'hidden' ? 'No hidden posts.' : p.filter === 'stories' ? 'No stories.' : 'No posts yet.';
      list.replaceChildren(stateBox('empty', msg));
      return;
    }
    list.replaceChildren(h('ul', { class: 'post-list' }, p.items.map(postRow)));
  }

  function postBadges(post) {
    const open = num(post.openReports);
    return h('div', { class: 'badges' },
      post.story ? badge('Story', 'story') : null,
      post.video ? badge('Video', 'kind') : null,
      hiddenBadge(post.hidden),
      post.authorDeleted ? badge('Deleted by author', 'muted', 'Kept as evidence until a moderator decides') : null,
      open > 0 ? badge(plural(open, 'open report'), 'alert') : null);
  }

  function postRow(post) {
    const who = personName(post.by);
    const thumb = num(post.pics) > 0
      ? pic(post.id, 0, { cls: 'media-thumb', video: post.video, alt: '' })
      : noPic('media-thumb');
    const row = h('li', { class: 'card post-row', dataset: { id: post.id } },
      h('button', { class: 'post-open', type: 'button', onclick: () => openPost(post.id) },
        thumb,
        h('span', { class: 'post-main' },
          h('span', { class: 'post-meta' },
            h('span', { class: 'person-name' }, who), repChip(post.by ? post.by.rep : 0),
            h('span', { class: 'muted small' }, timeEl(post.ts))),
          post.cap ? h('span', { class: 'post-cap' }, post.cap) : h('span', { class: 'post-cap quote-empty' }, 'No caption'),
          h('span', { class: 'muted small' }, `${plural(num(post.likes), 'like')} · ${plural(num(post.comments), 'comment')}`),
          postBadges(post))),
      h('div', { class: 'actions post-actions' },
        button(post.hidden ? 'Restore' : 'Hide', { sm: true, tone: post.hidden ? undefined : 'warn', onclick: () => togglePost(post, row) }),
        button('Delete', { sm: true, tone: 'danger', onclick: () => deletePost(post, row) })));
    return row;
  }

  function replacePostEverywhere(post) {
    const p = state.posts;
    const i = p.items.findIndex((x) => x.id === post.id);
    if (i >= 0) p.items[i] = post;
    for (const row of document.querySelectorAll('#posts-list .post-row')) {
      if (row.dataset.id === post.id) {
        const fresh = postRow(post);
        const hadFocus = row.contains(document.activeElement);
        row.replaceWith(fresh);
        if (hadFocus) fresh.querySelector('.post-open').focus();
      }
    }
  }

  function removePostEverywhere(id) {
    const p = state.posts;
    p.items = p.items.filter((x) => x.id !== id);
    for (const row of document.querySelectorAll('#posts-list .post-row')) {
      if (row.dataset.id === id) row.remove();
    }
    if (p.items.length === 0 && p.loaded) renderPosts();
  }

  /** Re-reads a post after a change and updates every place that shows it. */
  async function afterPostChange(id, fallback) {
    let fresh = null;
    try {
      const data = await api('/api/post' + query({ id }));
      fresh = data.post || null;
      if (state.detail.id === id) {
        state.detail.data = data;
        renderDetail();
      }
    } catch (e) {
      if (e.status === 404) {
        removePostEverywhere(id);
        if (state.detail.id === id) closeDetail();
      }
    }
    if (fresh) replacePostEverywhere(fresh);
    else if (fallback) replacePostEverywhere(fallback);
    if (state.queue.loaded) loadQueue({ quiet: true });
    loadStats();
  }

  async function togglePost(post, container) {
    const hide = !post.hidden;
    try {
      await busy(container, () => api('/api/post/hide', { id: post.id, hidden: hide }));
    } catch (e) {
      if (e.status !== 401) toast(`Couldn't ${hide ? 'hide' : 'restore'} the post: ${errText(e)}`, 'error');
      return;
    }
    toast(`${hide ? 'Hid' : 'Restored'} the post by ${personName(post.by)}.`, 'ok');
    await afterPostChange(post.id, Object.assign({}, post, { hidden: hide ? 'removed' : null }));
  }

  async function deletePost(post, container) {
    const ok = await confirmBox('Delete this post for good?', [
      `The ${post.story ? 'story' : 'post'} by ${personName(post.by)}, its pictures and its comments are removed. This can't be undone.`,
      num(post.openReports) > 0 ? `It has ${plural(num(post.openReports), 'open report')}. Consider deciding them in Review first.` : null,
    ].filter(Boolean), 'Delete post', 'danger');
    if (!ok) return;
    try {
      await busy(container, () => api('/api/post/delete', { id: post.id }));
    } catch (e) {
      if (e.status !== 401) toast("Couldn't delete the post: " + errText(e), 'error');
      return;
    }
    toast(`Deleted the post by ${personName(post.by)}.`, 'ok');
    removePostEverywhere(post.id);
    if (state.detail.id === post.id) closeDetail();
    if (state.queue.loaded) loadQueue({ quiet: true });
    loadStats();
  }

  function initPosts() {
    let timer = 0;
    const input = $('posts-q');
    input.value = '';
    const run = () => {
      clearTimeout(timer);
      const q = input.value.trim();
      if (q === state.posts.q && state.posts.loaded) return;
      state.posts.q = q;
      loadPosts(true);
    };
    $('posts-search').addEventListener('submit', (e) => { e.preventDefault(); run(); });
    input.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(run, 350); });
    for (const b of document.querySelectorAll('[data-filter]')) {
      b.addEventListener('click', () => {
        for (const o of document.querySelectorAll('[data-filter]')) o.setAttribute('aria-pressed', o === b ? 'true' : 'false');
        state.posts.filter = b.dataset.filter;
        loadPosts(true);
      });
    }
    $('posts-more').addEventListener('click', () => loadPosts(false));
  }

  // ---------------------------------------------------------------- post detail

  function closeDetail() {
    const dlg = $('detail');
    if (dlg.open) dlg.close();
  }

  async function openPost(id) {
    const d = state.detail;
    const dlg = $('detail');
    d.id = id;
    d.data = null;
    const seq = ++d.seq;
    setText($('detail-title'), 'Post');
    $('detail-body').replaceChildren(stateBox('loading', 'Loading the post…'));
    if (!dlg.open) dlg.showModal();
    $('detail-close').focus();
    try {
      const data = await api('/api/post' + query({ id }));
      if (seq !== d.seq) return;
      d.data = data;
      renderDetail();
    } catch (e) {
      if (seq !== d.seq || e.status === 401) return;
      const msg = e.status === 404 ? 'This post no longer exists. It may have been deleted for good.' : "Couldn't load the post: " + errText(e);
      $('detail-body').replaceChildren(stateBox('error', msg, e.status === 404 ? null : () => openPost(id)));
    }
  }

  async function reloadDetail() {
    const d = state.detail;
    if (!d.id) return;
    const seq = ++d.seq;
    try {
      const data = await api('/api/post' + query({ id: d.id }));
      if (seq !== d.seq) return;
      d.data = data;
      renderDetail();
      if (data.post) replacePostEverywhere(data.post);
    } catch (e) {
      if (e.status !== 401) toast("Couldn't refresh the post: " + errText(e), 'error');
    }
  }

  function renderDetail() {
    const d = state.detail;
    const data = d.data;
    const body = $('detail-body');
    if (!data || !data.post) {
      body.replaceChildren(stateBox('error', 'The relay sent no post.'));
      return;
    }
    const post = data.post;
    const comments = Array.isArray(data.comments) ? data.comments : [];
    const reports = Array.isArray(data.reports) ? data.reports : [];
    const who = personName(post.by);
    const byId = new Map(comments.map((c) => [c.id, c]));
    setText($('detail-title'), `${post.story ? 'Story' : 'Post'} by ${who}`);

    const head = h('div', { class: 'detail-head' },
      person(post.by),
      h('span', { class: 'muted small' }, timeEl(post.ts)),
      h('span', { class: 'muted small' }, `${plural(num(post.likes), 'like')} · ${plural(num(post.comments), 'comment')}`),
      h('span', { class: 'muted small mono', title: 'Post ID' }, post.id),
      postBadges(post));

    const actions = h('div', { class: 'actions' },
      button(post.hidden ? 'Restore post' : 'Hide post', { tone: post.hidden ? undefined : 'warn', onclick: () => togglePost(post, actions) }),
      button('Delete post', { tone: 'danger', onclick: () => deletePost(post, actions) }));

    const commentList = comments.length === 0
      ? stateBox('empty', 'No comments.')
      : h('ul', { class: 'comments' }, comments.map((c) => commentRow(post, c, byId)));

    const reportList = reports.length === 0
      ? stateBox('empty', 'No reports on this post or its comments.')
      : h('ol', { class: 'reports history' }, reports.map((r) => reportRow(r, byId)));

    body.replaceChildren(
      head,
      h('div', { class: 'gallery' }, gallery(post.id, post.pics, post.video, 'media-xl', who)),
      h('div', { class: 'detail-cap' }, h('span', { class: 'muted small' }, 'Caption'),
        post.cap ? h('p', { class: 'quote' }, post.cap) : h('p', { class: 'quote quote-empty' }, 'No caption')),
      actions,
      h('h3', { class: 'section-title' }, `Comments (${comments.length})`),
      commentList,
      h('h3', { class: 'section-title' }, `Report history (${reports.length})`),
      reportList);
  }

  function commentRow(post, c, byId) {
    const parent = c.replyTo ? byId.get(c.replyTo) : null;
    const row = h('li', { class: 'comment' + (c.hidden ? ' is-hidden' : '') },
      h('div', { class: 'comment-head' },
        person(c.by),
        h('span', { class: 'muted small' }, timeEl(c.ts)),
        parent ? h('span', { class: 'muted small' }, 'reply to ', personName(parent.by)) : (c.replyTo ? h('span', { class: 'muted small' }, 'reply') : null),
        h('span', { class: 'muted small' }, plural(num(c.likes), 'like')),
        h('span', { class: 'spacer' })),
      c.text ? h('p', { class: 'comment-text' }, c.text) : h('p', { class: 'comment-text quote-empty' }, 'Empty comment'),
      h('div', { class: 'comment-foot' },
        h('div', { class: 'badges' }, hiddenBadge(c.hidden), num(c.openReports) > 0 ? badge(plural(num(c.openReports), 'open report'), 'alert') : null),
        h('span', { class: 'spacer' })));
    const foot = row.querySelector('.comment-foot');
    foot.append(button(c.hidden ? 'Restore' : 'Hide', {
      sm: true, tone: c.hidden ? undefined : 'warn', aria: `${c.hidden ? 'Restore' : 'Hide'} comment by ${personName(c.by)}`,
      onclick: () => toggleComment(post, c, foot),
    }));
    return row;
  }

  async function toggleComment(post, c, container) {
    const hide = !c.hidden;
    try {
      await busy(container, () => api('/api/comment/hide', { postId: post.id, commentId: c.id, hidden: hide }));
    } catch (e) {
      if (e.status !== 401) toast(`Couldn't ${hide ? 'hide' : 'restore'} the comment: ${errText(e)}`, 'error');
      return;
    }
    toast(`${hide ? 'Hid' : 'Restored'} the comment by ${personName(c.by)}.`, 'ok');
    await reloadDetail();
    if (state.queue.loaded) loadQueue({ quiet: true });
  }

  function parseKey(key) {
    if (typeof key !== 'string') return null;
    if (key.startsWith('post:')) return { postId: key.slice(5), commentId: null };
    if (key.startsWith('comment:')) {
      const rest = key.slice(8);
      const i = rest.indexOf(':');
      if (i > 0) return { postId: rest.slice(0, i), commentId: rest.slice(i + 1) };
    }
    return null;
  }

  function reportRow(r, byId) {
    const k = parseKey(r.key);
    let target = 'Post';
    if (k && k.commentId) {
      const c = byId.get(k.commentId);
      target = c ? `Comment by ${personName(c.by)}: “${(c.text || '').slice(0, 80)}${(c.text || '').length > 80 ? '…' : ''}”` : 'Comment (no longer exists)';
    }
    const status = r.status || 'open';
    const tone = status === 'open' ? 'alert' : status === 'approved' ? 'danger' : status === 'rejected' ? 'warn' : 'muted';
    return h('li', { class: 'report' },
      h('div', { class: 'report-head' },
        badge(STATUSES[status] || status, tone),
        person(r.by),
        h('span', { class: 'report-weight' }, `weight ${num(r.weight)}`),
        h('span', { class: 'spacer' }),
        timeEl(r.ts)),
      h('div', { class: 'report-reason' }, badge(REASONS[r.reason] || REASONS.other, 'reason'), h('span', { class: 'muted small' }, target)),
      r.note ? h('p', { class: 'report-note' }, r.note) : null);
  }

  function initDetail() {
    const dlg = $('detail');
    $('detail-close').addEventListener('click', closeDetail);
    dlg.addEventListener('click', (e) => { if (e.target === dlg) closeDetail(); });
    dlg.addEventListener('close', () => {
      state.detail.id = null;
      state.detail.data = null;
      state.detail.seq++;
    });
  }

  // ---------------------------------------------------------------- players

  async function loadPlayers() {
    const p = state.players;
    const list = $('players-list');
    const seq = ++p.seq;
    p.loading = true;
    if (!p.loaded) list.replaceChildren(stateBox('loading', 'Loading players…'));
    list.setAttribute('aria-busy', 'true');
    try {
      const data = await api('/api/players' + query({ q: p.q, sort: p.sort, limit: 500 }));
      if (seq !== p.seq) return;
      p.items = Array.isArray(data.players) ? data.players : [];
      p.loaded = true;
      renderPlayers();
    } catch (e) {
      if (seq !== p.seq || e.status === 401) return;
      list.replaceChildren(stateBox('error', "Couldn't load players: " + errText(e), () => loadPlayers()));
    } finally {
      if (seq === p.seq) {
        p.loading = false;
        list.removeAttribute('aria-busy');
      }
    }
  }

  function renderPlayers() {
    const p = state.players;
    const list = $('players-list');
    if (p.items.length === 0) {
      list.replaceChildren(stateBox('empty', p.q ? 'No players match your search.' : 'No players yet.'));
      return;
    }
    const cols = ['Player', 'Reputation', 'Approved', 'False reports', 'Open reports', 'Posts', 'Status', ''];
    list.replaceChildren(h('div', { class: 'table-wrap' }, h('table', { class: 'table players' },
      h('thead', null, h('tr', null, cols.map((c) => h('th', { scope: 'col' }, c ? c : h('span', { class: 'sr-only' }, 'Actions'))))),
      h('tbody', null, p.items.map(playerRow)))));
  }

  function playerRow(pl) {
    const rep = num(pl.rep);
    const tr = h('tr', { class: pl.banned ? 'is-banned' : '' });
    append(tr, [
      h('td', { 'data-label': 'Player' }, h('span', { class: 'person-name', title: pl.uuid }, personName(pl))),
      h('td', { 'data-label': 'Reputation' }, h('span', { class: 'rep-cell' },
        h('span', { class: 'rep-num' }, `${rep}/${state.maxRep}`),
        bar(rep, state.maxRep, `Reputation of ${personName(pl)}`, rep >= state.maxRep ? 'ok' : 'accent'))),
      h('td', { 'data-label': 'Approved', class: 'num' }, num(pl.approved)),
      h('td', { 'data-label': 'False reports', class: 'num' + (num(pl.rejected) > 0 ? ' warn-text' : '') }, num(pl.rejected)),
      h('td', { 'data-label': 'Open reports', class: 'num' }, num(pl.reportsOpen)),
      h('td', { 'data-label': 'Posts', class: 'num' }, num(pl.posts)),
      h('td', { 'data-label': 'Status' }, pl.banned ? badge('Banned', 'danger') : badge('Active', 'ok')),
    ]);
    const actionCell = h('td', { class: 'cell-actions' });
    actionCell.append(button(pl.banned ? 'Unban' : 'Ban', {
      sm: true, tone: pl.banned ? undefined : 'danger', aria: `${pl.banned ? 'Unban' : 'Ban'} ${personName(pl)}`,
      onclick: () => toggleBan(pl, tr, actionCell),
    }));
    tr.append(actionCell);
    return tr;
  }

  async function toggleBan(pl, tr, cell) {
    const ban = !pl.banned;
    const name = personName(pl);
    const ok = await confirmBox(ban ? `Ban ${name}?` : `Unban ${name}?`,
      ban ? `${name} won't be able to post or comment on Instacraft until unbanned.`
        : `${name} will be able to post and comment on Instacraft again.`,
      ban ? 'Ban' : 'Unban', ban ? 'danger' : 'primary');
    if (!ok) return;
    try {
      await busy(cell, () => api('/api/player/ban', { uuid: pl.uuid, banned: ban }));
    } catch (e) {
      if (e.status !== 401) toast(`Couldn't ${ban ? 'ban' : 'unban'} ${name}: ${errText(e)}`, 'error');
      return;
    }
    pl.banned = ban;
    const fresh = playerRow(pl);
    tr.replaceWith(fresh);
    fresh.querySelector('.cell-actions button').focus();
    toast(`${ban ? 'Banned' : 'Unbanned'} ${name}.`, 'ok');
  }

  function initPlayers() {
    let timer = 0;
    const input = $('players-q');
    input.value = '';
    $('players-sort').value = state.players.sort;
    const run = () => {
      clearTimeout(timer);
      const q = input.value.trim();
      if (q === state.players.q && state.players.loaded) return;
      state.players.q = q;
      loadPlayers();
    };
    $('players-search').addEventListener('submit', (e) => { e.preventDefault(); run(); });
    input.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(run, 350); });
    $('players-sort').addEventListener('change', (e) => {
      state.players.sort = e.target.value === 'name' ? 'name' : 'rep';
      loadPlayers();
    });
  }

  // ---------------------------------------------------------------- log

  async function loadLog(reset) {
    const l = state.log;
    const list = $('log-list');
    const more = $('log-more');
    const seq = ++l.seq;
    l.loading = true;
    if (reset) list.replaceChildren(stateBox('loading', 'Loading the log…'));
    list.setAttribute('aria-busy', 'true');
    more.disabled = true;
    try {
      const data = await api('/api/log' + query({ limit: l.limit }));
      if (seq !== l.seq) return;
      l.entries = Array.isArray(data.entries) ? data.entries : [];
      l.loaded = true;
      renderLog();
      more.hidden = l.entries.length < l.limit || l.limit >= LOG_MAX;
    } catch (e) {
      if (seq !== l.seq || e.status === 401) return;
      if (!l.loaded || reset) {
        list.replaceChildren(stateBox('error', "Couldn't load the log: " + errText(e), () => loadLog(true)));
      } else {
        toast("Couldn't refresh the log: " + errText(e), 'error');
      }
    } finally {
      if (seq === l.seq) {
        l.loading = false;
        list.removeAttribute('aria-busy');
        more.disabled = false;
      }
    }
  }

  function renderLog() {
    const l = state.log;
    const list = $('log-list');
    if (l.entries.length === 0) {
      list.replaceChildren(stateBox('empty', 'No moderation actions yet.'));
      return;
    }
    const cols = ['Time', 'Moderator', 'Action', 'Item', 'Detail'];
    list.replaceChildren(h('div', { class: 'table-wrap' }, h('table', { class: 'table log' },
      h('thead', null, h('tr', null, cols.map((c) => h('th', { scope: 'col' }, c)))),
      h('tbody', null, l.entries.map(logRow)))));
  }

  const ACTION_TONES = {
    approve: 'danger', reject: 'warn', dismiss: 'muted', hide: 'warn', restore: 'ok', delete: 'danger',
    ban: 'danger', unban: 'ok', 'auto-hide': 'alert',
  };

  function logRow(e) {
    const mod = e.moderator || {};
    const auto = mod.id === 'auto';
    const k = parseKey(e.key);
    let item;
    if (k) {
      item = h('button', { class: 'linkish mono', type: 'button', title: 'Open the post', onclick: () => openPost(k.postId) }, e.key);
    } else {
      item = h('span', { class: 'mono' }, e.key || '—');
    }
    return h('tr', null,
      h('td', { 'data-label': 'Time' }, timeEl(e.ts)),
      h('td', { 'data-label': 'Moderator' }, h('span', { class: auto ? 'muted' : 'person-name', title: mod.id && !auto ? 'Discord ID ' + mod.id : undefined }, mod.name || mod.id || 'Unknown')),
      h('td', { 'data-label': 'Action' }, badge(ACTIONS[e.action] || e.action || '?', ACTION_TONES[e.action] || 'muted')),
      h('td', { 'data-label': 'Item', class: 'cell-item' }, item),
      h('td', { 'data-label': 'Detail', class: 'cell-detail' },
        typeof e.detail === 'string' ? e.detail : e.detail == null ? '' : JSON.stringify(e.detail)));
  }

  function initLog() {
    $('log-refresh').addEventListener('click', () => loadLog(false));
    $('log-more').addEventListener('click', () => {
      state.log.limit = Math.min(LOG_MAX, state.log.limit + LOG_PAGE);
      loadLog(false);
    });
  }

  // ---------------------------------------------------------------- start

  function startRefresh() {
    setInterval(() => {
      if (document.hidden || leaving) return;
      loadQueue({ quiet: state.queue.loaded });
      loadStats();
    }, QUEUE_REFRESH_MS);
    document.addEventListener('visibilitychange', () => {
      if (!document.hidden && Date.now() - state.queue.at > QUEUE_REFRESH_MS) {
        loadQueue({ quiet: state.queue.loaded });
        loadStats();
      }
    });
    // Keep relative times fresh in lists that don't auto-refresh.
    setInterval(() => {
      for (const t of document.querySelectorAll('time[datetime]')) {
        const ts = Date.parse(t.getAttribute('datetime'));
        if (!isNaN(ts)) setText(t, relTime(ts));
      }
    }, 60000);
  }

  async function start() {
    initConfirm();
    initTabs();
    initPosts();
    initPlayers();
    initLog();
    initDetail();
    $('logout').addEventListener('click', logout);
    $('queue-refresh').addEventListener('click', () => { loadQueue({ quiet: state.queue.loaded }); loadStats(); });
    try {
      await loadMe();
    } catch (e) {
      if (e.status === 401) return;
      $('me-name').textContent = 'unknown';
      toast("Couldn't load your account: " + errText(e) + ' Actions may fail until you reload.', 'error');
    }
    await loadStats();
    showTab(window.location.hash.slice(1) || 'review', false);
    startRefresh();
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
