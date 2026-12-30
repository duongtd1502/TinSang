'use strict';
/* Giao diện. Mọi chữ từ báo và từ AI đều đưa vào bằng textContent, không bao giờ là HTML. */
const N = window.Native, $view = document.getElementById('view'), $toast = document.getElementById('toast');
const WEEK = ['Chủ nhật', 'Thứ Hai', 'Thứ Ba', 'Thứ Tư', 'Thứ Năm', 'Thứ Sáu', 'Thứ Bảy'];
const ICON = {
  back: 'M15 5l-7 7 7 7', next: 'M9 5l7 7-7 7', check: 'M5 13l4 4L19 7', cal: 'M4 6h16v14H4zM4 10h16M8 3v5M16 3v5',
  gear: 'M4 7h10M18 7h2M4 17h2M10 17h10M14 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0M6 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0',
};
// Trang tạo khóa API của từng hãng; mở bằng trình duyệt của máy
const KEY_PAGE = { gemini: 'https://aistudio.google.com/apikey', claude: 'https://platform.claude.com/settings/keys', openai: 'https://platform.openai.com/api-keys' };
const topics = JSON.parse(N.topics()), info = JSON.parse(N.info());
let state = { step: '', error: '', ready: false }, days = [], day = null, screen = { name: 'today' }, tested = {}, update = null, feedback = '';
window.addEventListener('error', e => N.log(e.message + ' dòng ' + e.lineno));

function h(tag, props, ...kids) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (k.startsWith('on')) e.addEventListener(k.slice(2), v);
    else if (k === 'class' || k.startsWith('aria') || k === 'for') { if (v !== false && v != null) e.setAttribute(k, v); }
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
const nameOf = id => (topics.find(t => t.id === id) || { name: '' }).name;
const today = () => { const d = new Date(); return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); };
let toastTimer;
function toast(m) { $toast.textContent = m; $toast.classList.add('on'); clearTimeout(toastTimer); toastTimer = setTimeout(() => $toast.classList.remove('on'), 4000); }

function reload() { days = JSON.parse(N.days()); }
function openDay(date) { if (!day || day.date !== date) { const s = N.day(date); day = s ? JSON.parse(s) : null; } return day; }
function go(name, more) { screen = Object.assign({ name }, more); draw(); }
const readCount = d => d.items.filter(i => i.read).length;

function draw(keep) {
  const old = $view.querySelector('.body'), top = keep && old ? old.scrollTop : 0;
  N.bar(screen.name === 'done');
  $view.replaceChildren(SCREENS[screen.name]());
  const b = $view.querySelector('.body');
  if (b) b.scrollTop = top;
}
const clock = () => { const s = Math.max(0, Math.round((Date.now() - (state.began || Date.now())) / 1000)); return s < 60 ? s + ' giây' : Math.floor(s / 60) + ' phút ' + s % 60 + ' giây'; };
setInterval(() => { const e = document.getElementById('clock'); if (e) e.textContent = clock(); }, 1000);
/** Khung báo đang lấy tin hoặc lỗi; chỉ hiện khi tờ hôm nay chưa có. */
function status() {
  if (days.some(d => d.date === today())) return null;
  if (state.step) return h('div', { class: 'note' }, h('span', { 'aria-live': 'polite' }, state.step + '…'), ' ', h('span', { id: 'clock' }, clock()), '\nCứ làm việc khác cũng được.');
  if (state.error) return h('div', { class: 'note bad' }, 'Chưa làm được tờ hôm nay.\n' + state.error, h('button', { class: 'src', style: 'display:block', onclick: () => go('log') }, 'Xem nhật ký'));
  return null;
}

const SCREENS = {
  today() {
    const date = screen.date || (days.length ? days[days.length - 1].date : '');
    const d = date && openDay(date), isLast = days.length && date === days[days.length - 1].date;
    const gear = icon(ICON.gear, 'Cài đặt', () => go('settings')), cal = icon(ICON.cal, 'Các ngày trước', () => go('calendar', { sel: date }), !days.length);
    if (!d) {
      const busy = !!state.step;
      return h('div', { class: 'page' }, bar(h('h1', {}, 'Tin Sáng'), gear),
        h('div', { class: 'body' }, h('div', { class: 'story' }, h('h1', {}, state.ready ? 'Chưa có tờ tin nào' : 'Nhập khóa API để bắt đầu'),
          h('p', {}, state.ready ? 'App tự lấy tin mỗi sáng. Muốn xem ngay thì bấm nút bên dưới.' : 'Chỉ cần một khóa Gemini, Claude hoặc ChatGPT. Khóa được mã hóa và chỉ lưu trong máy này.')), status()),
        h('div', { class: 'foot' }, h('button', { class: 'big', disabled: busy, onclick: () => state.ready ? N.fetch() : go('settings') }, busy ? 'Đang lấy tin' : state.ready ? 'Lấy tin ngay' : 'Nhập khóa API'),
          !state.ready && h('button', { class: 'link', onclick: () => N.open(KEY_PAGE.gemini) }, 'Lấy khóa Gemini miễn phí')));
    }
    const [y, m, n] = parts(date), unread = d.items.find(i => !i.read), missing = isLast && date !== today();
    return h('div', { class: 'page' },
      bar(isLast ? null : icon(ICON.back, 'Về các ngày trước', () => go('calendar', { sel: date })), h('span', { class: 't' }, 'Tháng ' + m + ', ' + y), cal, gear),
      h('div', { class: 'body' },
        h('div', { class: 'date' }, h('b', {}, String(n)), h('div', {}, h('strong', {}, week(date)), h('span', { class: 'soft' }, d.items.length + ' tin, đã đọc ' + readCount(d)))),
        isLast && status(),
        topics.map(t => {
          const list = d.items.filter(i => i.topic === t.id);
          return list.length ? h('section', { class: 'group' }, h('h2', {}, t.name), list.map(i =>
            h('button', { class: 'item' + (i.read ? ' read' : ''), onclick: () => go('story', { date, id: i.id }) }, h('span', {}, i.title), i.read && svg(ICON.check, 'Đã đọc')))) : null;
        }),
        h('p', { class: 'soft', style: 'padding:16px 24px 8px' }, 'Tóm tắt bởi ' + d.ai + '.' + (d.broken && d.broken.length ? ' Hôm đó không lấy được: ' + d.broken.join('; ') + '.' : ''))),
      h('div', { class: 'foot' },
        missing && !state.step && state.ready ? h('button', { class: 'big', onclick: () => N.fetch() }, 'Lấy tin hôm nay')
          : unread ? h('button', { class: 'big', onclick: () => go('story', { date, id: unread.id }) }, readCount(d) ? 'Đọc tiếp' : 'Bắt đầu đọc')
            : h('button', { class: 'big', onclick: () => go('calendar', { sel: date }) }, 'Xem các ngày trước')));
  },
  story() {
    const d = openDay(screen.date), at = d.items.findIndex(i => i.id === screen.id), i = d.items[at];
    if (!i.read) { i.read = true; N.markRead(d.date, i.id); const x = days.find(q => q.date === d.date); if (x) x.read = readCount(d); }
    const same = d.items.filter(q => q.topic === i.topic), rest = d.items.slice(at + 1).concat(d.items.slice(0, at)), next = rest.find(q => !q.read);
    const t = i.time ? new Date(i.time) : null, when = t ? ', ' + pad(t.getHours()) + ':' + pad(t.getMinutes()) + ' ngày ' + t.getDate() + '/' + (t.getMonth() + 1) : '';
    return h('div', { class: 'page' },
      bar(icon(ICON.back, 'Về danh sách tin', () => go('today', { date: d.date })), h('span', { class: 't' }, nameOf(i.topic)), h('span', { style: 'padding-right:16px' }, 'Tin ' + (same.indexOf(i) + 1) + '/' + same.length)),
      h('div', { class: 'body' }, h('article', { class: 'story' }, h('h1', {}, i.title),
        h('section', {}, h('h2', {}, 'Chuyện gì?'), h('p', {}, i.what)),
        h('section', {}, h('h2', {}, 'Vì sao?'), h('p', {}, i.why)),
        h('section', { class: 'me' }, h('h2', {}, 'Ảnh hưởng gì tới mình?'), h('p', {}, i.impact), h('p', { class: 'soft', style: 'margin-top:4px' }, 'AI suy ra từ bài báo.')),
        !i.full && h('p', { class: 'soft' }, 'App không đọc được toàn bài, chỉ dựa vào mô tả ngắn của báo. Nên mở bài gốc.'),
        h('button', { class: 'src', onclick: () => N.open(i.url) }, 'Mở bài gốc: ' + i.source + when))),
      h('div', { class: 'foot' }, h('button', { class: 'big', onclick: () => next ? go('story', { date: d.date, id: next.id }) : go('done', { date: d.date }) }, next ? 'Tin tiếp theo' : 'Đọc xong')));
  },
  done() {
    const n = parts(screen.date)[2];
    return h('div', { class: 'done' }, h('div', { class: 'stack', 'aria-hidden': 'true' }, h('div', { class: 'sheet' }), h('div', { class: 'sheet' }), h('div', { class: 'sheet' }, String(n))),
      h('h1', {}, 'Xong rồi,', h('br'), 'đi làm thôi!'), h('p', {}, 'Đủ ' + openDay(screen.date).items.length + ' tin. Tờ này đã cất vào lịch, xem lại lúc nào cũng được.'),
      h('button', { class: 'big', onclick: () => go('calendar', { sel: screen.date }) }, 'Xem các ngày trước'), h('button', { class: 'link', onclick: () => go('today', { date: screen.date }) }, 'Xem lại tờ này'));
  },
  calendar() {
    const sel = screen.sel, [y, m] = screen.month || parts(sel), key = y + '-' + pad(m), first = days[0].date.slice(0, 7), last = days[days.length - 1].date.slice(0, 7);
    const move = k => { const t = new Date(y, m - 1 + k, 1); screen.month = [t.getFullYear(), t.getMonth() + 1]; draw(); };
    const blank = (new Date(y, m - 1, 1).getDay() + 6) % 7, total = new Date(y, m, 0).getDate(), d = openDay(sel);
    return h('div', { class: 'page' },
      bar(icon(ICON.back, 'Về tờ tin mới nhất', () => go('today')), h('h1', {}, 'Các ngày trước')),
      h('div', { class: 'body' },
        h('div', { style: 'display:flex;align-items:center;padding:6px 8px 0' }, icon(ICON.back, 'Tháng trước', () => move(-1), key <= first), h('strong', { style: 'flex:1;text-align:center;font-weight:600' }, 'Tháng ' + m + ', ' + y), icon(ICON.next, 'Tháng sau', () => move(1), key >= last)),
        h('div', { class: 'cal' }, ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map(x => h('i', {}, x)), Array.from({ length: blank }, () => h('span')),
          Array.from({ length: total }, (_, k) => {
            const date = key + '-' + pad(k + 1), x = days.find(q => q.date === date);
            const mark = h('em', {}); if (x) { const u = h('u'); u.style.width = 100 * x.read / x.all + '%'; mark.append(u); } else mark.style.visibility = 'hidden';
            return h('button', { class: date === sel ? 'on' : '', disabled: !x, 'aria-pressed': String(date === sel), 'aria-label': 'Ngày ' + (k + 1) + (x ? ', đã đọc ' + x.read + ' trên ' + x.all + ' tin' : ', không có tin'), onclick: () => { screen.sel = date; screen.month = [y, m]; draw(true); } }, String(k + 1), mark);
          })),
        d && h('div', { class: 'mini' }, h('h2', {}, week(sel) + ', ' + parts(sel)[2] + ' tháng ' + parts(sel)[1]), h('span', { class: 'soft' }, 'Đã đọc ' + readCount(d) + '/' + d.items.length + ' tin'),
          h('dl', {}, topics.map(t => { const i = d.items.find(q => q.topic === t.id); return i ? [h('dt', {}, t.name), h('dd', {}, i.title)] : null; }).flat()))),
      d && h('div', { class: 'foot' }, h('button', { class: 'big', onclick: () => go('today', { date: sel }) }, 'Mở đủ ' + d.items.length + ' tin')));
  },
  log() {
    const text = N.logs();
    return h('div', { class: 'page' }, bar(icon(ICON.back, 'Về Cài đặt', () => go('settings')), h('h1', {}, 'Nhật ký và góp ý')),
      h('div', { class: 'body' }, h('section', { class: 'set' },
        h('label', { for: 'fb', style: 'margin-top:0' }, 'Bạn thấy gì chưa ổn?'), h('textarea', { id: 'fb', maxLength: 2000, value: feedback, placeholder: 'Ví dụ: tin Thế giới số 2 tóm tắt sai', oninput: e => { feedback = e.target.value; } }),
        h('p', { class: 'soft', style: 'margin-top:6px' }, 'Nhật ký có tên máy, đường dẫn bài báo và lỗi; không có khóa API. Chỉ gửi đi khi bạn bấm.'),
        h('div', { class: 'row' }, h('button', { class: 'btn', onclick: () => N.copyLogs(feedback) }, 'Chép'), h('button', { class: 'btn', disabled: !text, onclick: () => { N.clearLogs(); go('log'); } }, 'Xóa nhật ký')),
        h('button', { class: 'btn w', disabled: !!state.step || !state.ready, onclick: () => { N.trial(); toast('Đang chờ Android cho chạy'); } }, state.step ? 'Đang chạy: ' + state.step : 'Chạy thử để đo tốc độ'),
        h('p', { class: 'soft', style: 'margin-top:6px' }, 'Tốn khoảng 3 lượt gọi AI. Tờ hôm nay nếu đã có thì giữ nguyên.'),
        h('pre', { class: 'log' }, text || 'Chưa có gì. Hãy lấy tin một lần rồi quay lại đây.'))),
      h('div', { class: 'foot' }, h('button', { class: 'big', onclick: () => N.shareLogs(feedback) }, 'Gửi góp ý kèm nhật ký')));
  },
  settings() {
    const s = JSON.parse(N.settings()), time = pad(Math.floor(s.minute / 60)) + ':' + pad(s.minute % 60);
    const save = (p, input) => {
      if (!input.value.trim()) return toast('Hãy dán khóa vào ô trước');
      if (N.setKey(p.id, input.value) !== 'ok') return toast('Máy không lưu được khóa này');
      input.value = ''; state.ready = true; tested[p.id] = { message: 'Đang thử khóa…' }; drawSettings(); N.test(p.id);
    };
    return h('div', { class: 'page' }, bar(icon(ICON.back, 'Về tờ tin', () => go('today')), h('h1', {}, 'Cài đặt')),
      h('div', { class: 'body' },
        h('section', { class: 'set' }, h('h2', {}, 'Khóa API'), h('p', { class: 'soft' }, 'Khóa được mã hóa, chỉ lưu trong máy này. AI chính lỗi hoặc hết lượt thì app tự dùng AI khác có khóa; Claude và ChatGPT tính tiền theo lượt.'),
          s.ai.map(p => {
            const input = h('input', { id: 'k-' + p.id, type: 'password', autocomplete: 'off', placeholder: p.on ? 'Đã lưu, đuôi ' + p.tail : 'Dán khóa vào đây' }), r = tested[p.id];
            return h('div', { class: 'key' }, h('div', { class: 'keyhead' }, h('label', { for: 'k-' + p.id }, p.name), h('button', { class: 'src', 'aria-label': 'Lấy khóa ' + p.name + ', mở trang web', onclick: () => N.open(KEY_PAGE[p.id]) }, 'Lấy khóa')), input,
              h('div', { class: 'row' }, h('button', { class: 'btn', onclick: () => save(p, input) }, 'Lưu và thử'),
                p.on && h('button', { class: 'btn', onclick: () => { N.setKey(p.id, ''); delete tested[p.id]; state.ready = JSON.parse(N.settings()).ai.some(q => q.on); drawSettings(); } }, 'Xóa khóa')),
              r && h('p', { class: 'res ' + (r.ok === true ? 'good' : r.ok === false ? 'bad' : ''), 'aria-live': 'polite' }, r.message));
          }),
          h('label', { for: 'main' }, 'AI chính'), h('select', { id: 'main', onchange: e => N.set('main', e.target.value) }, s.ai.map(p => h('option', { value: p.id, selected: p.id === s.main }, p.name)))),
        h('section', { class: 'set' }, h('h2', {}, 'Tờ tin'),
          h('label', { for: 'time' }, 'Giờ lấy tin'), h('input', { id: 'time', type: 'time', value: time, onchange: e => { const [a, b] = e.target.value.split(':').map(Number); if (!isNaN(a + b)) { N.set('minute', String(a * 60 + b)); toast('Đã đổi giờ lấy tin'); } } }),
          h('p', { class: 'soft', style: 'margin-top:6px' }, 'Android có thể chạy trễ để tiết kiệm pin, nên đặt sớm hơn giờ bạn đọc khoảng một tiếng.'),
          h('label', { for: 'about' }, 'Vài dòng về bạn'), h('textarea', { id: 'about', maxLength: 300, value: s.about, placeholder: 'Ví dụ: kỹ sư, hay dùng Excel và Python', onchange: e => { N.set('about', e.target.value); toast('Đã lưu'); } }),
          h('p', { class: 'soft', style: 'margin-top:6px' }, 'AI dùng để viết phần “Ảnh hưởng gì tới mình?”. Nội dung này được gửi cho hãng AI, đừng ghi thông tin riêng tư.'),
          h('button', { class: 'btn w', onclick: () => N.pinWidget() }, 'Thêm widget ra màn hình chính')),
        h('section', { class: 'set' }, h('h2', {}, 'Nguồn tin'), topics.map(t => h('p', { style: 'margin-top:6px' }, h('strong', { style: 'font-weight:600' }, t.name + ': '), t.feeds.join(', ')))),
        h('section', { class: 'set' }, h('h2', {}, 'Nhật ký và góp ý'), h('p', { class: 'soft' }, 'Ghi lại từng bước lấy tin và thời gian, để tìm chỗ chậm hoặc lỗi.'), h('button', { class: 'btn w', onclick: () => go('log') }, 'Mở nhật ký')),
        h('section', { class: 'set', style: 'padding-bottom:28px' }, h('h2', {}, 'Phiên bản ' + info.version + (info.trial ? ' (bản thử)' : '')),
          info.trial ? h('p', { class: 'soft' }, 'Bản thử không tự cập nhật.') : [
            update && update.name ? h('p', {}, 'Có bản ' + update.name + '. ' + (update.notes || '')) : null, update && update.message ? h('p', { class: 'res' }, update.message) : null,
            h('button', { class: 'btn w', onclick: () => { const get = update && update.name; update = Object.assign({}, get ? update : {}, { message: get ? 'Đang tải…' : 'Đang kiểm tra…' }); draw(true); get ? N.downloadUpdate() : N.checkUpdate(true); } }, update && update.name ? 'Tải và cài đặt' : 'Kiểm tra cập nhật')])));
  },
};

window.nat = (event, data) => {
  if (event === 'state') {
    const was = days.length ? days[days.length - 1].date : '';
    state = data; reload();
    const now = days.length ? days[days.length - 1].date : '';
    if (now !== was) { if (screen.name === 'today' && (!screen.date || screen.date === was)) return go('today'); }
    if (screen.name === 'today') draw(true);
    else if (screen.name === 'log') drawSettings();
  } else if (event === 'target') {
    reload(); day = null;
    const [date, id] = data.path.split('/'), d = days.some(x => x.date === date) && openDay(date);
    if (d) id && d.items.some(i => i.id === id) ? go('story', { date, id }) : go('today', { date });
  } else if (event === 'tested') { tested[data.id] = data; if (screen.name === 'settings') drawSettings(); }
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
  if (screen.name === 'today' && (!screen.date || !days.length || screen.date === days[days.length - 1].date)) return false;
  if (screen.name === 'story') go('today', { date: screen.date });
  else if (screen.name === 'log') go('settings');
  else if (screen.name === 'today') go('calendar', { sel: screen.date });
  else go('today');
  return true;
};
reload();
draw();
N.ready();
