'use strict';
/* Giao diện. Mọi chữ từ báo và từ AI đều đưa vào bằng textContent, không bao giờ là HTML. */
const N = window.Native, $view = document.getElementById('view'), $toast = document.getElementById('toast');
const WEEK = ['Chủ nhật', 'Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy'];
const ICON = {
  back: 'M15 5l-7 7 7 7', next: 'M9 5l7 7-7 7', check: 'M5 13l4 4L19 7', cal: 'M4 6h16v14H4zM4 10h16M8 3v5M16 3v5',
  star: 'M12 3l2.2 6.8L21 12l-6.8 2.2L12 21l-2.2-6.8L3 12l6.8-2.2z', clock: 'M12 7v5l3 2M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0', person: 'M8 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0M4 20c1-4 4-6 8-6s7 2 8 6',
  feed: 'M5 5a14 14 0 0 1 14 14M5 11a8 8 0 0 1 8 8M5 18h.5', grid: 'M4 4h7v7H4zM13 4h7v7h-7zM4 13h16v7H4z', page: 'M5 4h14v16H5zM9 9h6M9 13h6M9 17h3', down: 'M12 4v11M7 10l5 5 5-5M5 20h14',
  again: 'M20 11a8 8 0 0 0-14.5-4L3 9.5M3 4v5.500h5.500M4 13a8 8 0 0 0 14.500 4L21 14.500M21 20v-5.500h-5.500', spin: 'M12 3a9 9 0 1 0 9 9', dot: 'M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0', disk: 'M5 6c0-4 14-4 14 0v12c0 4-14 4-14 0zM5 6c0 4 14 4 14 0M5 12c0 4 14 4 14 0',
  bell: 'M6 16v-5a6 6 0 0 1 12 0v5l1.500 2h-15zM10 21h4',
  gear: 'M4 7h10M18 7h2M4 17h2M10 17h10M14 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0M6 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0',
};
// Trang tạo khóa API của từng hãng; mở bằng trình duyệt của máy
const KEY_PAGE = { gemini: 'https://aistudio.google.com/apikey', claude: 'https://platform.claude.com/settings/keys', openai: 'https://platform.openai.com/api-keys' };
const USE_PAGE = { gemini: 'https://aistudio.google.com/rate-limit', claude: 'https://platform.claude.com/usage', openai: 'https://platform.openai.com/usage' };
/* Màu hệ thống của iOS: trên sáng, dưới đậm */
const C = { blue: ['#1E9BFF', '#007AFF'], green: ['#4CD964', '#30C353'], orange: ['#FFA033', '#FF8A00'], red: ['#FF5A50', '#FF3126'], indigo: ['#7472F2', '#5856D6'], gray: ['#A3A3A8', '#87878C'] };
const AI_COLOR = { gemini: C.blue, claude: C.orange, openai: C.green };
const topics = JSON.parse(N.topics()), info = JSON.parse(N.info());
let state = { step: '', error: '', ready: false }, days = [], day = null, screen = { name: 'today' }, tested = {}, update = null, feedback = '';
window.addEventListener('error', e => N.log(e.message + ' dòng ' + e.lineno));

function h(tag, props, ...kids) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (k.startsWith('on')) v && e.addEventListener(k.slice(2), v);
    else if (k === 'class' || k.startsWith('aria') || k === 'for') { if (v !== false && v != null) e.setAttribute(k, v); }
    else if (k === 'dataset') Object.assign(e.dataset, v);
    else e[k] = v;
  }
  for (const c of kids.flat()) if (c != null && c !== false) e.append(c);
  return e;
}
function svg(d, label) {
  const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg'), p = document.createElementNS('http://www.w3.org/2000/svg', 'path');
  s.setAttribute('viewBox', '0 0 24 24');
  if (label) { s.setAttribute('role', 'img'); s.setAttribute('aria-label', label); } else s.setAttribute('aria-hidden', 'true');
  p.setAttribute('d', d); s.append(p);
  return s;
}
const icon = (d, label, onclick, disabled) => h('button', { class: 'icon', 'aria-label': label, onclick, disabled: !!disabled }, svg(d));
const bar = (...k) => h('header', { class: 'bar' }, ...k);
const pad = n => String(n).padStart(2, '0');
const parts = d => d.split('-').map(Number);
const week = d => { const [y, m, n] = parts(d); return WEEK[new Date(y, m - 1, n).getDay()]; };
const hue = id => { const k = (topics.find(t => t.id === id) || { tone: 'vn' }).tone; return '--hue:var(--' + k + ');--soft-bg:var(--' + k + '-bg);--soft-line:var(--' + k + '-line)'; }; // màu của mảng, giống widget
const nameOf = id => (topics.find(t => t.id === id) || { name: '' }).name;
const today = () => { const d = new Date(); return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); };
let toastTimer;
function toast(m) { $toast.textContent = m; $toast.classList.add('on'); clearTimeout(toastTimer); toastTimer = setTimeout(() => $toast.classList.remove('on'), 4000); }

function reload() { days = JSON.parse(N.days()); }
/** Bản trước khi lấy lại tin, chỉ để xem. */
let before = null;
function openPrev(date) { if (!before || before.date !== date) { const s = N.prev(date); before = s ? JSON.parse(s) : null; } return before; }
const dayOf = s => s.prev ? openPrev(s.date) : openDay(s.date);
function openDay(date) { if (!day || day.date !== date) { const s = N.day(date); day = s ? JSON.parse(s) : null; } return day; }
/** Chỗ đang xem trong danh sách tin, để quay lại đúng chỗ cũ. shown: ngày và lượt đang hiện. */
let shown = '', spot = { shown: '', top: 0 };
function go(name, more) {
  const from = screen, list = $view.querySelector('.body');
  if (from.name === 'today' && list) spot = { shown, top: list.scrollTop };
  screen = Object.assign({ name }, more); draw();
  if (name !== 'today' || from.name === 'today' || from.name === 'done' || from.name === 'calendar') return;
  const body = $view.querySelector('.body');
  if (spot.shown === shown) body.scrollTop = spot.top;
  // Đọc liền mấy tin rồi mới thoát thì tin vừa đọc có thể ở xa chỗ cũ: đưa nó vào giữa màn hình
  const item = from.name === 'story' && [...body.querySelectorAll('.item')].find(e => e.dataset.id === from.id);
  if (!item) return;
  const a = item.getBoundingClientRect(), b = body.getBoundingClientRect();
  if (a.top < b.top || a.bottom > b.bottom) body.scrollTop += a.top - b.top - (b.height - a.height) / 2;
}
const readCount = d => d.items.filter(i => i.read).length;
const TURN = ['Sáng', 'Trưa', 'Chiều'];
const turnOf = i => i.turn || 0, turnItems = (d, n) => d.items.filter(i => turnOf(i) === n), lastTurn = d => Math.max(...d.items.map(turnOf));
const hhmm = m => pad(Math.floor(m / 60)) + ':' + pad(m % 60);

function draw(keep) {
  const old = $view.querySelector('.body'), top = keep && old ? old.scrollTop : 0;
  N.bar(screen.name === 'done' ? 'green' : LIGHT.includes(screen.name) ? 'light' : screen.name === 'story' ? dayOf(screen).items.find(i => i.id === screen.id).topic : 'red');
  $view.replaceChildren(SCREENS[screen.name](), ...(screen.sheet ? [sheet(screen.sheet)] : []));
  const b = $view.querySelector('.body');
  if (b) b.scrollTop = top;
}
const clock = () => { const s = Math.max(0, Math.round((Date.now() - (state.began || Date.now())) / 1000)); return s < 60 ? s + ' giây' : Math.floor(s / 60) + ' phút ' + s % 60 + ' giây'; };
setInterval(() => { const e = document.getElementById('clock'); if (e) e.textContent = clock(); }, 1000);
/** Khung báo đang lấy tin hoặc lỗi; chỉ hiện khi tờ hôm nay chưa có. */
function status() {
  if (state.step && !state.doing) return h('div', { class: 'note' }, h('span', { 'aria-live': 'polite' }, state.step + '…'), ' ', h('span', { id: 'clock' }, clock()), '\nCứ làm việc khác cũng được.');
  if (state.error && !state.step && (state.due || !days.some(d => d.date === today()))) return h('div', { class: 'note bad' }, 'Chưa lấy được tin mới.\n' + state.error, h('button', { class: 'src', style: 'display:block', onclick: () => go('log') }, 'Xem nhật ký'));
  return null;
}

/* Lấy lại tin cho hợp mô tả mới */
const turnsOf = d => [0, 1, 2].filter(k => turnItems(d, k).length || (d.turns || []).some(t => t.turn === k));
function openSheet(date) { screen.sheet = date; draw(true); const e = $view.querySelector('.ask .opt'); if (e) e.focus({ preventScroll: true }); }
function closeSheet() { screen.sheet = null; draw(true); }
function redo(date, turns) {
  screen.sheet = null;
  if (N.redo(date, turns.join(',')) !== 'ok') { draw(true); return toast('Đang bận lấy tin khác, thử lại sau nhé'); }
  state.redoError = '';
  go('today', { date, turn: turns.length > 1 ? null : turns[0] });
  toast('Đang chờ Android cho chạy');
}
function sheet(date) {
  const d = openDay(date), all = turnsOf(d), k = Math.max(...all), isToday = date === today();
  const opt = (text, note, turns) => h('button', { class: 'opt', onclick: () => redo(date, turns) }, h('b', {}, text), h('small', {}, note));
  return h('div', { class: 'ask', onclick: e => e.target === e.currentTarget && closeSheet() },
    h('div', { class: 'ask-in', role: 'dialog', 'aria-modal': 'true', 'aria-label': 'Lấy lại tin nào?' },
      h('div', { class: 'ask-head' }, h('h2', {}, 'Lấy lại tin nào?'), h('p', {}, 'Tin đã đọc được giữ. Tin chưa đọc được chọn lại theo mô tả của bạn. Bản trước xem lại được trong 7 ngày.')),
      isToday ? opt('Lượt ' + TURN[k], 'Lượt mới nhất, khoảng 3 lần gọi AI', [k]) : opt('Cả ngày ' + parts(date)[2] + '/' + parts(date)[1], 'Gộp thành một danh sách, khoảng 3–4 lần gọi AI', [0]),
      isToday && all.length > 1 && opt('Cả ' + all.length + ' lượt hôm nay', all.map(i => TURN[i]).join(', ') + ', khoảng ' + all.length * 3 + ' lần gọi AI', all)),
    h('button', { class: 'ask-in ask-no', onclick: closeSheet }, 'Để sau'));
}
/** Khung ở đầu danh sách: đang chọn lại, lỗi, hoặc kết quả. */
function again(date, turn, meta) {
  if (state.step && state.doing === 'redo' && state.redoDate === date) {
    const at = /tóm tắt|bài gốc/.test(state.step) ? 2 : /chọn/.test(state.step) ? 1 : 0;
    return h('section', { class: 'redo', 'aria-live': 'polite' }, h('h2', {}, state.redoTurn >= 0 ? 'Đang chọn lại tin buổi ' + TURN[state.redoTurn].toLowerCase() : 'Đang chọn lại tin cho bạn'),
      h('ul', {}, ['Đọc tin từ các báo', 'Chọn tin hợp với mô tả của bạn', 'Đọc bài gốc và tóm tắt'].map((x, k) => h('li', { class: k === at ? 'now' : k > at ? 'wait' : '' }, svg(k < at ? ICON.check : k === at ? ICON.spin : ICON.dot, k < at ? 'Xong' : k === at ? 'Đang làm' : 'Chưa làm'), x))),
      h('p', {}, 'Bạn cứ đọc tin bên dưới, có tin mới app sẽ tự thay. ', h('span', { id: 'clock', 'aria-live': 'off' }, clock())));
  }
  if (state.redoError && !state.step && state.redoDate === date) return h('div', { class: 'note bad' }, 'Chưa lấy lại được tin.\n' + state.redoError, h('button', { class: 'src', style: 'display:block', onclick: () => openSheet(date) }, 'Thử lại'));
  const r = meta.redo;
  return r ? h('section', { class: 'redo' }, h('h2', {}, 'Đã chọn lại theo mô tả của bạn'), h('p', {}, (r.added ? 'Thêm ' + r.added + ' tin mới' : 'Không có tin nào mới hơn') + (r.kept ? ', giữ ' + r.kept + ' tin cũ.' : '.')),
    N.prev(date) && h('button', { class: 'src', onclick: () => { before = null; go('today', { date, turn, prev: true }); } }, 'Xem bản trước')) : null;
}

/* Mảnh ghép cho Cài đặt kiểu iOS */
const LIGHT = ['settings', 'ai', 'about', 'sources', 'log'];
const tile = (icon, color) => { const t = h('span', { class: 'tile' }, svg(ICON[icon])); t.style.background = 'linear-gradient(' + color + ')'; return t; };
const row = r => h(r.tap ? 'button' : 'div', { class: 'cell', onclick: r.tap || null }, tile(r.icon, r.color), h('span', { class: 'in' }, h('span', { class: 'tx' }, r.text), r.value && h('span', { class: 'val' }, r.value), r.tap && svg(ICON.next)));
const mb = n => n < 1048576 ? Math.max(1, Math.round(n / 1024)) + ' KB' : (n / 1048576).toFixed(1).replace('.', ',') + ' MB';
const action = (text, tap, off) => h('button', { class: 'cell', disabled: !!off, onclick: tap }, h('span', { class: 'in act' }, text));
const group = (title, cells, foot, bad) => h('section', { class: 'grp' }, title && h('h2', {}, title), h('div', { class: 'card' }, cells), foot && h('p', { class: bad ? 'bad' : '' }, foot));
const ios = (backText, backLabel, back, title, large, ...kids) => h('div', { class: 'page ios' },
  h('header', { class: 'nav' }, h('button', { class: 'back', 'aria-label': backLabel, onclick: back }, svg(ICON.back), backText), !large && h('h1', {}, title), h('span')),
  h('div', { class: 'body' }, large && h('h1', { class: 'large' }, title), ...kids));

const SCREENS = {
  today() {
    const date = screen.date || (days.length ? days[days.length - 1].date : '');
    const prev = !!screen.prev, d = date && (prev ? openPrev(date) : openDay(date)), isLast = days.length && date === days[days.length - 1].date;
    const gear = icon(ICON.gear, 'Cài đặt', () => go('settings')), cal = icon(ICON.cal, 'Các ngày trước', () => go('calendar', { sel: date }));
    if (!d) {
      const busy = !!state.step && !state.doing;
      return h('div', { class: 'page' }, bar(h('h1', {}, 'Tin Sáng'), gear),
        h('div', { class: 'body' }, h('div', { class: 'story' }, h('h1', {}, state.ready ? 'Chưa có tờ tin nào' : 'Nhập khóa API để bắt đầu'),
          h('p', {}, state.ready ? 'App tự lấy tin ba lần mỗi ngày. Muốn xem ngay thì bấm nút bên dưới.' : 'Chỉ cần một khóa Gemini, Claude hoặc ChatGPT. Khóa được mã hóa và chỉ lưu trong máy này.')), status()),
        h('div', { class: 'foot' }, h('button', { class: 'big', disabled: busy, onclick: () => state.ready ? N.fetch() : go('ai', { id: 'gemini' }) }, busy ? 'Đang lấy tin' : state.ready ? 'Lấy tin ngay' : 'Nhập khóa API'),
          !state.ready && h('button', { class: 'link', onclick: () => N.open(KEY_PAGE.gemini) }, 'Lấy khóa Gemini miễn phí')));
    }
    const isToday = date === today(), turn = screen.turn == null || !turnItems(d, screen.turn).length ? lastTurn(d) : screen.turn, items = turnItems(d, turn);
    shown = date + '#' + turn + (prev ? '#prev' : '');
    const [y, m, n] = parts(date), unread = items.find(i => !i.read), want = !prev && isLast && state.ready && !state.step && (state.due || !isToday);
    const meta = (d.turns || []).find(t => t.turn === turn) || d, when = meta.redo ? meta.redo.at : meta.made, made = when && isToday ? new Date(when) : null, busyTurn = k => state.step && state.doing === 'redo' && state.redoDate === date && state.redoTurn === k, many = isToday || lastTurn(d) > 0;
    const tab = (t, k) => { const has = turnItems(d, k).length, left = turnItems(d, k).filter(i => !i.read).length; return h('button', { class: k === turn ? 'on' : '', disabled: !has, 'aria-pressed': String(k === turn), onclick: () => go('today', { date: screen.date, turn: k, prev }) }, t, h('small', {}, !prev && busyTurn(k) ? 'đang lấy lại' : has ? (left ? 'còn ' + left : 'đã xong') : (d.turns || []).some(t => t.turn === k) ? 'không có tin hợp' : isToday && state.slots ? hhmm(state.slots[k]) : 'không có')); };
    return h('div', { class: 'page' },
      prev ? bar(icon(ICON.back, 'Về bản đang dùng', () => go('today', { date })), h('h1', {}, 'Bản trước khi lấy lại'))
        : bar(isLast ? null : icon(ICON.back, 'Về các ngày trước', () => go('calendar', { sel: date })), h('span', { class: 't' }, 'Tháng ' + m + ', ' + y), icon(ICON.again, 'Lấy lại tin', () => openSheet(date), !!state.step || !state.ready), cal, gear),
      h('div', { class: 'body' },
        h('div', { class: 'date' }, h('b', {}, String(n)), h('div', {}, h('strong', {}, week(date)), h('span', { class: 'soft' }, items.length + ' tin, đã đọc ' + items.filter(i => i.read).length), made && h('span', { class: 'soft', style: 'display:block' }, (meta.redo ? 'Lấy lại lúc ' : 'Lấy lúc ') + hhmm(made.getHours() * 60 + made.getMinutes())))),
        many && h('div', { class: 'tabs' }, TURN.map(tab)),
        !prev && isLast && status(), !prev && again(date, turn, meta),
        topics.map(t => {
          const list = items.filter(i => i.topic === t.id);
          return list.length ? h('section', { class: 'group', style: hue(t.id) }, h('h2', {}, t.name), list.map(i =>
            h('button', { class: 'item' + (i.read ? ' read' : ''), dataset: { id: i.id }, onclick: () => go('story', { date, id: i.id, prev }) }, h('span', {}, i.title), i.bad ? h('small', {}, 'Không hợp') : i.read ? svg(ICON.check, 'Đã đọc') : !prev && i.fresh && h('small', { class: 'new' }, 'Mới')))) : null;
        }),
        h('p', { class: 'soft', style: 'padding:16px 24px 8px' }, 'Tóm tắt bởi ' + meta.ai + '.' + (meta.broken && meta.broken.length ? ' Lượt này không lấy được: ' + meta.broken.join('; ') + '.' : ''))),
      h('div', { class: 'foot' },
        prev ? h('button', { class: 'big', disabled: !!state.step, onclick: () => {
          if (N.restore(date) !== 'ok') return toast('Chưa đổi lại được');
          before = day = null; reload(); go('today', { date }); toast('Đã dùng lại bản trước');
        } }, 'Dùng lại bản này') : want ? h('button', { class: 'big', onclick: () => N.fetch() }, state.slot > 0 ? 'Lấy tin buổi ' + TURN[state.slot].toLowerCase() : 'Lấy tin hôm nay')
          : unread ? h('button', { class: 'big', onclick: () => go('story', { date, id: unread.id }) }, items.some(i => i.read) ? 'Đọc tiếp' : 'Bắt đầu đọc')
            : h('button', { class: 'big', onclick: () => go('calendar', { sel: date }) }, 'Xem các ngày trước')));
  },
  story() {
    const prev = !!screen.prev, d = dayOf(screen), i = d.items.find(i => i.id === screen.id);
    if (!i.read && !prev) { i.read = true; N.markRead(d.date, i.id); const x = days.find(q => q.date === d.date); if (x) x.read = readCount(d); }
    const turn = turnOf(i), mine = turnItems(d, turn), k = mine.indexOf(i), same = mine.filter(q => q.topic === i.topic), next = prev ? mine[k + 1] : mine.slice(k + 1).concat(mine.slice(0, k)).find(q => !q.read);
    const t = i.time ? new Date(i.time) : null, when = t ? ', ' + pad(t.getHours()) + ':' + pad(t.getMinutes()) + ' ngày ' + t.getDate() + '/' + (t.getMonth() + 1) : '';
    return h('div', { class: 'page read-page', style: hue(i.topic) },
      bar(icon(ICON.back, 'Về danh sách tin', () => go('today', { date: d.date, turn, prev })), h('span', { class: 't' }, nameOf(i.topic)), h('span', { style: 'padding-right:16px' }, 'Tin ' + (same.indexOf(i) + 1) + '/' + same.length)),
      h('div', { class: 'body' }, h('article', { class: 'story' }, h('h1', {}, i.title),
        h('section', {}, h('h2', {}, 'Chuyện gì?'), h('p', {}, i.what)),
        h('section', {}, h('h2', {}, 'Vì sao?'), h('p', {}, i.why)),
        h('section', { class: 'me' }, h('h2', {}, 'Ảnh hưởng gì tới mình?'), h('p', {}, i.impact), h('p', { class: 'soft', style: 'margin-top:4px' }, 'AI suy ra từ bài báo.')),
        !i.full && h('p', { class: 'soft' }, i.raw ? 'Lúc lấy tin AI đang bận nên chưa tóm tắt tin này. Phần trên là mô tả ngắn của báo.' : 'App không đọc được toàn bài, chỉ dựa vào mô tả ngắn của báo. Nên mở bài gốc.'),
        h('button', { class: 'src', onclick: () => N.open(i.url) }, 'Mở bài gốc: ' + i.source + when))),
      h('div', { class: 'foot' }, h('button', { class: 'big', onclick: () => next ? go('story', { date: d.date, id: next.id, prev }) : prev ? go('today', { date: d.date, turn, prev }) : go('done', { date: d.date, turn }) }, next ? 'Tin tiếp theo' : prev ? 'Về danh sách' : 'Đọc xong'),
        !prev && h('button', { class: 'link', 'aria-pressed': String(!!i.bad), onclick: () => { i.bad = !i.bad; N.markBad(d.date, i.id, i.bad); draw(true); } }, i.bad ? 'AI sẽ tránh tin kiểu này. Hoàn tác' : 'Tin này không hợp với tôi')));
  },
  done() {
    const n = parts(screen.date)[2];
    return h('div', { class: 'done' }, h('div', { class: 'stack', 'aria-hidden': 'true' }, h('div', { class: 'sheet' }), h('div', { class: 'sheet' }), h('div', { class: 'sheet' }, String(n))),
      h('h1', {}, 'Xong rồi,', h('br'), 'đi làm thôi!'), h('p', {}, 'Đủ ' + turnItems(openDay(screen.date), screen.turn).length + ' tin' + (lastTurn(openDay(screen.date)) > 0 || screen.date === today() ? ' buổi ' + TURN[screen.turn].toLowerCase() : '') + '. Tờ này đã cất vào lịch, xem lại lúc nào cũng được.'),
      h('button', { class: 'big', onclick: () => go('calendar', { sel: screen.date }) }, 'Xem các ngày trước'), h('button', { class: 'link', onclick: () => go('today', { date: screen.date, turn: screen.turn }) }, 'Xem lại tờ này'));
  },
  calendar() {
    const now = today(), sel = screen.sel || now, [y, m] = screen.month || parts(sel), key = y + '-' + pad(m), [ty, tm] = parts(now);
    const move = k => { const t = new Date(y, m - 1 + k, 1); screen.month = [t.getFullYear(), t.getMonth() + 1]; draw(); };
    const blank = (new Date(y, m - 1, 1).getDay() + 6) % 7, total = new Date(y, m, 0).getDate(), d = openDay(sel), name = week(sel) + ', ' + parts(sel)[2] + ' tháng ' + parts(sel)[1];
    const mine = state.step && state.doing === sel, failed = !state.step && state.pastDate === sel && state.pastError;
    return h('div', { class: 'page' },
      bar(icon(ICON.back, 'Về tờ tin mới nhất', () => go('today')), h('h1', {}, 'Các ngày trước')),
      h('div', { class: 'body' },
        h('div', { style: 'display:flex;align-items:center;padding:6px 8px 0' }, icon(ICON.back, 'Tháng trước', () => move(-1), ty * 12 + tm - y * 12 - m >= 12), h('strong', { style: 'flex:1;text-align:center;font-weight:600' }, 'Tháng ' + m + ', ' + y), icon(ICON.next, 'Tháng sau', () => move(1), y * 12 + m >= ty * 12 + tm)),
        h('div', { class: 'cal' }, ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map(x => h('i', {}, x)), Array.from({ length: blank }, () => h('span')),
          Array.from({ length: total }, (_, k) => {
            const date = key + '-' + pad(k + 1), x = days.find(q => q.date === date);
            const mark = h('em', {}); if (x) { const u = h('u'); u.style.width = 100 * x.read / x.all + '%'; mark.append(u); } else mark.style.visibility = 'hidden';
            return h('button', { class: (date === sel ? 'on' : '') + (x ? '' : ' none'), disabled: !x && date >= now, 'aria-pressed': String(date === sel), 'aria-label': 'Ngày ' + (k + 1) + (x ? ', đã đọc ' + x.read + ' trên ' + x.all + ' tin' : date < now ? ', chưa tải' : ', không có tin'), onclick: () => { screen.sel = date; screen.month = [y, m]; draw(true); } }, String(k + 1), mark);
          })),
        d ? h('div', { class: 'mini' }, h('h2', {}, name), h('span', { class: 'soft' }, 'Đã đọc ' + readCount(d) + '/' + d.items.length + ' tin'),
          h('dl', {}, topics.map(t => { const i = d.items.find(q => q.topic === t.id); return i ? [h('dt', { style: hue(t.id) }, t.name), h('dd', {}, i.title)] : null; }).flat()))
          : h('div', { class: 'mini' }, h('h2', {}, name), h('p', { class: 'soft' }, sel >= now ? 'Tờ hôm nay chưa có.' : 'Chưa có tờ tin ngày này. App có thể tải lại từ kho tin của VnExpress, Tuổi Trẻ và Thanh Niên, tốn khoảng 3–4 lượt gọi AI.')),
        mine && h('div', { class: 'note' }, h('span', { 'aria-live': 'polite' }, state.step + '…'), ' ', h('span', { id: 'clock' }, clock()), '\nCứ làm việc khác cũng được.'),
        failed && h('div', { class: 'note bad' }, state.pastError)),
      h('div', { class: 'foot' }, d ? h('button', { class: 'big', onclick: () => go('today', { date: sel }) }, 'Mở đủ ' + d.items.length + ' tin')
        : sel < now ? h('button', { class: 'big', disabled: !!state.step || !state.ready, onclick: () => { N.past(sel); toast('Đang chờ Android cho chạy'); } }, mine ? 'Đang tải' : state.step ? 'Đang bận lấy tin khác' : failed ? 'Thử lại' : 'Tải tin ngày ' + parts(sel)[2] + '/' + parts(sel)[1])
          : h('button', { class: 'big', onclick: () => go('today') }, 'Về tờ mới nhất')));
  },
  settings() {
    const s = JSON.parse(N.settings());
    const found = update && update.name;
    return ios('Tin Sáng', 'Về tờ tin', () => go('today'), 'Cài đặt', true,
      group('AI tóm tắt', s.ai.map(p => row({ icon: 'star', color: AI_COLOR[p.id], text: p.name, value: !p.on ? 'Chưa có khóa' : p.id === s.main ? 'AI chính' : 'Dự phòng', tap: () => go('ai', { id: p.id }) })),
        'AI chính lỗi hoặc hết lượt thì app tự chuyển sang AI dự phòng.'),
      group('Giờ cập nhật', s.slots.map((m, k) => h('label', { class: 'cell' }, tile('clock', [C.orange, C.red, C.indigo][k]), h('span', { class: 'in' }, h('span', { class: 'tx' }, TURN[k]),
        h('input', { id: 'time' + k, type: 'time', value: hhmm(m), onchange: e => {
          const [a, b] = e.target.value.split(':').map(Number), v = a * 60 + b;
          if (isNaN(v) || (k > 0 && v <= s.slots[k - 1]) || (k < 2 && v >= s.slots[k + 1])) { toast('Giờ phải theo thứ tự sáng, trưa, chiều'); e.target.value = hhmm(s.slots[k]); return; }
          s.slots[k] = v; N.set(k ? 'minute' + k : 'minute', String(v)); toast('Đã đổi giờ cập nhật');
        } }), svg(ICON.next)))), 'Mỗi lần thêm tối đa 12 tin mới đúng chủ đề, tin của lần trước vẫn giữ. Android có thể chạy trễ để tiết kiệm pin.'),
      group('Thông báo', [
        h('button', { class: 'cell', role: 'switch', 'aria-checked': String(!!s.notify), onclick: () => { N.notifyMe(!s.notify); drawSettings(); } }, tile('bell', C.red), h('span', { class: 'in' }, h('span', { class: 'tx' }, 'Báo tin mới và khi lấy tin lỗi'), h('span', { class: 'switch' + (s.notify ? ' on' : '') }))),
        s.notify && action('Gửi thử một thông báo', () => toast(N.tryNotify() === 'ok' ? 'Khóa màn hình đi, 10 giây nữa sẽ báo' : 'Android đang chặn thông báo')),
        action('Mở cài đặt thông báo của máy', () => N.notifySettings()),
      ], 'Chỉ báo khi bạn không mở app. Lấy tin hỏng thì app tự thử lại, hỏng tới lần thứ hai mới báo.'),
      group('Tờ tin', [
        row({ icon: 'person', color: C.blue, text: 'Vài dòng về bạn', value: s.about ? 'Đã ghi' : 'Chưa ghi', tap: () => go('about') }),
        row({ icon: 'feed', color: C.orange, text: 'Nguồn tin', value: topics.filter(t => !t.old).length + ' chủ đề', tap: () => go('sources') }),
      ]),
      group('Màn hình chính', [row({ icon: 'grid', color: C.indigo, text: 'Thêm widget', tap: () => N.pinWidget() })]),
      group('Hỗ trợ', [
        row({ icon: 'disk', color: C.indigo, text: 'Dung lượng đang dùng', value: mb(s.size) }),
        row({ icon: 'page', color: C.gray, text: 'Nhật ký và góp ý', tap: () => go('log') }),
        info.trial ? row({ icon: 'down', color: C.green, text: 'Bản thử, không tự cập nhật', value: info.version })
          : row({ icon: 'down', color: C.green, text: found ? 'Tải và cài đặt bản ' + update.name : 'Kiểm tra cập nhật', value: found ? '' : info.version, tap: () => {
            update = Object.assign({}, found ? update : {}, { message: found ? 'Đang tải…' : 'Đang kiểm tra…' }); drawSettings(); found ? N.downloadUpdate() : N.checkUpdate(true);
          } }),
      ], update && [update.message, found && update.notes].filter(Boolean).join('\n')));
  },
  ai() {
    const s = JSON.parse(N.settings()), p = s.ai.find(x => x.id === screen.id), main = p.id === s.main && p.on, r = tested[p.id];
    const input = h('input', { id: 'k-' + p.id, type: 'password', autocomplete: 'off', placeholder: p.on ? 'Đã lưu, đuôi ' + p.tail : 'Dán khóa vào đây' });
    const save = () => {
      if (input.value.trim()) {
        if (N.setKey(p.id, input.value) !== 'ok') return toast('Máy không lưu được khóa này');
        input.value = ''; state.ready = true;
        const now = JSON.parse(N.settings()); // AI chính chưa có khóa thì lấy luôn AI vừa nhập
        if (!now.ai.find(x => x.id === now.main).on) N.set('main', p.id);
      } else if (!p.on) return toast('Hãy dán khóa vào ô trước');
      tested[p.id] = { message: 'Đang thử…' }; drawSettings(); N.test(p.id);
    };
    const status = !p.on ? 'Chưa có khóa' : !r ? 'Đã lưu, chưa thử' : r.ok === true ? 'Chạy tốt' : r.ok === false ? 'Có lỗi' : r.message;
    return ios('Cài đặt', 'Về Cài đặt', () => go('settings'), p.name, false,
      group('', [h('label', { class: 'cell' }, h('span', { class: 'in' }, h('span', { class: 'tx' }, 'Khóa API'), input)), action('Lưu và thử', save, r && r.ok === undefined)], 'Khóa được mã hóa, chỉ lưu trong máy này.'),
      group('', [
        h('div', { class: 'cell' }, h('span', { class: 'in', 'aria-live': 'polite' }, h('span', { class: 'tx' }, 'Trạng thái'), h('span', { class: 'val' + (r && r.ok === true ? ' good' : r && r.ok === false ? ' bad' : '') }, status))),
        action(p.id === 'gemini' ? 'Lấy khóa miễn phí' : 'Lấy khóa', () => N.open(KEY_PAGE[p.id])), action(p.id === 'gemini' ? 'Xem hạn mức' : 'Xem mức đã dùng', () => N.open(USE_PAGE[p.id])),
      ], r && r.ok === false ? r.message : 'Hai mục này mở trang web của hãng.' + (p.id === 'gemini' ? '' : ' ' + p.name + ' tính tiền theo lượt gọi.'), r && r.ok === false),
      group('', [h('button', { class: 'cell', 'aria-pressed': String(main), disabled: main || !p.on, onclick: () => { N.set('main', p.id); drawSettings(); } }, h('span', { class: 'in' }, h('span', { class: 'tx' }, 'Dùng làm AI chính'), h('span', { class: 'switch' + (main ? ' on' : '') })))],
        main ? 'Muốn đổi, mở một AI khác đã có khóa rồi bật mục này.' : p.on ? 'AI chính được gọi trước mỗi sáng.' : 'Cần nhập khóa trước.'),
      p.on && group('', [h('button', { class: 'cell', onclick: () => {
        if (!screen.sure) { screen.sure = true; return drawSettings(); }
        screen.sure = false; N.setKey(p.id, ''); delete tested[p.id];
        const left = JSON.parse(N.settings()).ai.filter(q => q.on); state.ready = left.length > 0; if (left.length && p.id === s.main) N.set('main', left[0].id);
        drawSettings();
      } }, h('span', { class: 'in mid bad' }, screen.sure ? 'Chạm lần nữa để xóa' : 'Xóa khóa'))]));
  },
  about() {
    const s = JSON.parse(N.settings()), last = days.length && days[days.length - 1].date === today() ? openDay(today()) : null;
    const count = h('span', {}, s.about.length + '/300'), hint = h('p', {}), title = h('h2', {});
    // Tờ hôm nay được chọn theo mô tả nào: giống, khác, hoặc chưa rõ vì làm từ bản app cũ
    const compare = text => {
      const k = last && Math.max(...turnsOf(last)), t = last && (last.turns || []).find(x => x.turn === k), used = t && t.about;
      const same = used === text.trim();
      title.textContent = used == null || same ? 'Lấy lại tin hôm nay' : 'Mô tả vừa thay đổi';
      hint.textContent = used == null ? 'Tin hôm nay có thể được chọn theo mô tả cũ.' : same ? 'Tin mới nhất đã chọn theo mô tả này.' : 'Tin hôm nay vẫn được chọn theo mô tả cũ.';
    };
    compare(s.about);
    return ios('Cài đặt', 'Về Cài đặt', () => go('settings'), 'Vài dòng về bạn', false,
      group('', [h('textarea', { id: 'about', class: 'plain', 'aria-label': 'Vài dòng về bạn', maxLength: 300, value: s.about, placeholder: 'Ví dụ: kỹ sư, hay dùng Excel và Python', oninput: e => { N.set('about', e.target.value); count.textContent = e.target.value.length + '/300'; compare(e.target.value); } }), h('div', { class: 'count' }, h('span', {}, 'Tự lưu khi bạn gõ'), count)],
        'Nội dung này được gửi cho AI để chọn tin và viết phần “Ảnh hưởng gì tới mình?”. Đừng ghi số tiền, số giấy tờ hay tên công ty.'),
      last && h('section', { class: 'grp' }, h('div', { class: 'card offer' }, h('div', {}, tile('again', C.blue), h('div', {}, title, hint)),
        h('button', { class: 'big', disabled: !!state.step || !state.ready, onclick: () => openSheet(today()) }, state.step ? 'Đang bận lấy tin' : 'Lấy lại tin')), h('p', {}, 'Không lấy lại thì mô tả này được dùng từ lượt kế tiếp.')),
      s.bad > 0 && group('Tin bạn đã loại', [action('Quên các tin đã loại', () => { N.forgetBad(); drawSettings(); toast('AI không còn tránh các tin này'); })], 'AI đang tránh tin giống ' + s.bad + ' tin bạn bấm “Không hợp”. Chỉ nhớ 40 tin gần nhất.'));
  },
  sources() {
    return ios('Cài đặt', 'Về Cài đặt', () => go('settings'), 'Nguồn tin', false,
      topics.filter(t => !t.old).map(t => group(t.name, t.feeds.map(f => h('div', { class: 'cell' }, h('span', { class: 'in' }, h('span', { class: 'tx' }, f)))))));
  },
  log() {
    const text = N.logs();
    return ios('Cài đặt', 'Về Cài đặt', () => go('settings'), 'Nhật ký và góp ý', false,
      group('Bạn thấy gì chưa ổn?', [h('textarea', { id: 'fb', 'aria-label': 'Bạn thấy gì chưa ổn?', maxLength: 2000, value: feedback, placeholder: 'Ví dụ: tin Thế giới số 2 tóm tắt sai', oninput: e => { feedback = e.target.value; } }),
        action('Gửi góp ý kèm nhật ký', () => N.shareLogs(feedback)), action('Chép để dán vào chat', () => N.copyLogs(feedback))], 'Nhật ký có tên máy, đường dẫn bài báo và lỗi; không có khóa API. Chỉ gửi đi khi bạn bấm.'),
      group('', [action(state.step ? 'Đang chạy: ' + state.step : 'Chạy thử để đo tốc độ', () => { N.trial(); toast('Đang chờ Android cho chạy'); }, !!state.step || !state.ready)], 'Tốn khoảng 3 lượt gọi AI. Tờ hôm nay nếu đã có thì giữ nguyên.'),
      group('Nhật ký', [h('pre', { class: 'log' }, text || 'Chưa có gì. Hãy lấy tin một lần rồi quay lại đây.'), text && h('button', { class: 'cell', onclick: () => { N.clearLogs(); drawSettings(); } }, h('span', { class: 'in mid bad' }, 'Xóa nhật ký'))]));
  },
};

window.nat = (event, data) => {
  if (event === 'state') {
    const was = days.length ? days[days.length - 1].date : '';
    state = data; reload();
    const x = day && days.find(q => q.date === day.date), more = x && (x.all !== day.items.length || (x.rev || 0) !== (day.rev || 0));
    if (more) {
      const lost = screen.name === 'story' && !screen.prev && screen.date === x.date; // đang đọc dở một tin mà tờ vừa đổi
      const grew = lastTurn(day); day = null; before = null;
      if (screen.name === 'today' && openDay(x.date) && lastTurn(day) !== grew) screen.turn = null; // vừa có lượt mới
      if (lost && !openDay(x.date).items.some(i => i.id === screen.id)) return go('today', { date: x.date });
    }
    const now = days.length ? days[days.length - 1].date : '';
    if (now !== was) { if (screen.name === 'today' && (!screen.date || screen.date === was)) return go('today'); }
    if (screen.name === 'today') draw(true);
    else if (screen.name === 'calendar') draw(true);
    else if (screen.name === 'log' || screen.name === 'about') drawSettings();
  } else if (event === 'target') {
    reload(); day = null;
    const [date, id] = data.path.split('/'), d = days.some(x => x.date === date) && openDay(date);
    if (d) id && d.items.some(i => i.id === id) ? go('story', { date, id }) : go('today', { date });
  } else if (event === 'notify') { if (screen.name === 'settings') drawSettings(); }
  else if (event === 'tested') { tested[data.id] = data; if (screen.name === 'ai') drawSettings(); }
  else if (event === 'update') { update = data; if (screen.name === 'settings') drawSettings(); else if (data.name) toast('Có bản ' + data.name + '. Mở Cài đặt để cập nhật.'); }
  else if (event === 'message') toast(data.message);
};
/** Vẽ lại Cài đặt mà không mất chữ đang gõ dở. */
function drawSettings() {
  const typed = {};
  for (const e of $view.querySelectorAll('input,textarea')) typed[e.id] = e.value;
  const focus = document.activeElement && document.activeElement.id;
  draw(true);
  for (const id in typed) { const e = document.getElementById(id); if (e && typed[id]) e.value = typed[id]; }
  if (focus && document.getElementById(focus)) document.getElementById(focus).focus();
}
window.onBack = () => {
  if (screen.sheet) { closeSheet(); return true; }
  if (screen.prev && screen.name === 'today') { go('today', { date: screen.date }); return true; }
  if (screen.name === 'today' && (!screen.date || !days.length || screen.date === days[days.length - 1].date)) return false;
  if (screen.name === 'story') go('today', { date: screen.date, prev: screen.prev, turn: turnOf(dayOf(screen).items.find(i => i.id === screen.id)) });
  else if (LIGHT.includes(screen.name) && screen.name !== 'settings') go('settings');
  else if (screen.name === 'today') go('calendar', { sel: screen.date });
  else go('today');
  return true;
};
reload();
draw();
N.ready();
