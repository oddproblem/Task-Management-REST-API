'use strict';

const API = (location.port === '3000' || location.protocol === 'file:') ? 'http://localhost:8080' : location.origin;
const DAYS_BACK = 14, DAYS_AHEAD = 13, MAX_SQUARES = 7, FINISHED_SHOWN = 5;

const $ = id => document.getElementById(id);
const state = { token: localStorage.getItem('token'), tasks: [], day: null, query: '', editing: null, allFinished: false, landed: null };

/* ---------- Dates: everything is a local yyyy-mm-dd key ---------- */
const key = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const toDate = k => { const [y, m, d] = k.split('-').map(Number); return new Date(y, m - 1, d); };
const addDays = (k, n) => { const d = toDate(k); d.setDate(d.getDate() + n); return key(d); };
const today = () => key(new Date());
const finishedOn = t => t.completed && t.completedAt ? key(new Date(t.completedAt)) : null;
const isLate = t => !t.completed && t.dueDate && t.dueDate < today();

function dayName(k) {
    const now = today();
    if (k === now) return 'Today';
    if (k === addDays(now, 1)) return 'Tomorrow';
    if (k === addDays(now, -1)) return 'Yesterday';
    const sameYear = k.slice(0, 4) === now.slice(0, 4);
    return toDate(k).toLocaleDateString(undefined, { weekday: 'short', day: 'numeric', month: 'short', ...(sameYear ? {} : { year: 'numeric' }) });
}

/* Builds an element. Text always goes in as text nodes, never as HTML. */
function el(tag, props = {}, ...children) {
    const node = document.createElement(tag);
    for (const [name, value] of Object.entries(props)) {
        if (name === 'class') node.className = value;
        else if (name.startsWith('on')) node.addEventListener(name.slice(2), value);
        else if (value !== null && value !== false) node.setAttribute(name, value);
    }
    node.append(...children.filter(c => c !== null && c !== false));
    return node;
}

/* ---------- API ---------- */
async function api(path, method = 'GET', body, options = {}) {
    let res;
    try {
        res = await fetch(API + path, {
            method,
            headers: {
                ...(body ? { 'Content-Type': 'application/json' } : {}),
                ...(state.token ? { Authorization: `Bearer ${state.token}` } : {})
            },
            body: body ? JSON.stringify(body) : undefined,
            ...options
        });
    } catch {
        throw new Error('Can’t reach the server. Check your connection and try again.');
    }
    if (res.status === 401 && !path.startsWith('/auth/')) {
        signOut();
        throw new Error('Your session has ended. Sign in again.');
    }
    const data = res.status === 204 ? null : await res.json().catch(() => null);
    if (!res.ok) throw new Error(data?.message || `The server returned an error (${res.status}).`);
    return data;
}

async function loadTasks() {
    const tasks = [];
    for (let page = 0; ; page++) {
        const result = await api(`/tasks?size=100&page=${page}`);
        tasks.push(...result.content);
        if (result.last) break;
    }
    state.tasks = tasks;
    render();
}

/* ---------- Sign in and sign up ---------- */
let signingUp = false;

function setAuthMode(signUp) {
    signingUp = signUp;
    const form = $('auth-form');
    $('auth-title').textContent = signUp ? 'Create your account' : 'Sign in to your tasks';
    $('auth-submit').textContent = signUp ? 'Create account' : 'Sign in';
    $('auth-switch-text').textContent = signUp ? 'Already have an account?' : 'New here?';
    $('auth-switch').textContent = signUp ? 'Sign in' : 'Create an account';
    $('name-field').hidden = $('password-hint').hidden = !signUp;
    form.username.required = signUp;
    form.password.minLength = signUp ? 6 : 0;
    form.password.autocomplete = signUp ? 'new-password' : 'current-password';
    $('auth-error').hidden = true;
}

async function submitAuth(event) {
    event.preventDefault();
    const form = event.target;
    const body = { email: form.email.value.trim(), password: form.password.value };
    if (signingUp) body.username = form.username.value.trim();
    $('auth-submit').disabled = true;
    $('auth-error').hidden = true;
    try {
        const data = await api(signingUp ? '/auth/register' : '/auth/login', 'POST', body);
        state.token = data.token;
        localStorage.setItem('token', data.token);
        localStorage.setItem('userEmail', data.email);
        form.reset();
        showApp();
    } catch (error) {
        $('auth-error').textContent = error.message;
        $('auth-error').hidden = false;
    } finally {
        $('auth-submit').disabled = false;
    }
}

function signOut() {
    flushDelete();
    state.token = null;
    state.tasks = [];
    state.day = null;
    state.query = $('search').value = '';
    localStorage.removeItem('token');
    localStorage.removeItem('userEmail');
    if ($('editor').open) $('editor').close();
    $('app').hidden = true;
    $('auth').hidden = false;
}

function showApp() {
    $('auth').hidden = true;
    $('app').hidden = false;
    $('email').textContent = localStorage.getItem('userEmail') || '';
    render();
    loadTasks().catch(fail);
}

/* ---------- Quick add: "Send invoice friday !high" ---------- */
const WEEKDAYS = ['sunday', 'monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday'];

function parseTask(text) {
    let title = text.trim(), priority = null, dueDate = null;
    title = title.replace(/(^|\s)!(high|medium|low)(?=\s|$)/gi, (_, space, p) => { priority = p.toUpperCase(); return space; }).replace(/\s+/g, ' ').trim();

    // A date only counts at the end, so "Plan Friday demo" keeps its title.
    const match = title.match(/^(.+?)\s(?:(today|tomorrow|\d{4}-\d{2}-\d{2})|in (\d{1,3}) days?|(sun|mon|tue|tues|wed|thu|thur|thurs|fri|sat|sunday|monday|tuesday|wednesday|thursday|friday|saturday))$/i);
    if (match) {
        const [, rest, word, count, weekday] = match;
        if (word) {
            const w = word.toLowerCase();
            dueDate = w === 'today' ? today() : w === 'tomorrow' ? addDays(today(), 1) : w;
            if (key(toDate(dueDate)) !== dueDate) dueDate = null;
        } else if (count) {
            dueDate = addDays(today(), Number(count));
        } else {
            const target = WEEKDAYS.findIndex(d => d.startsWith(weekday.toLowerCase().slice(0, 3)));
            dueDate = addDays(today(), (target - new Date().getDay() + 7) % 7 || 7);
        }
        if (dueDate) title = rest;
    }
    return { title, priority, dueDate };
}

function previewTask() {
    const { priority, dueDate } = parseTask($('new-task').value);
    const parts = [];
    if (dueDate) parts.push(`due ${dayName(dueDate).replace(/^(Today|Tomorrow)$/, w => w.toLowerCase())}`);
    if (priority) parts.push(`${priority.toLowerCase()} priority`);
    $('parsed').textContent = parts.length ? `Will be added as ${parts.join(', ')}` : '';
}

async function addTask(event) {
    event.preventDefault();
    const input = $('new-task');
    const task = parseTask(input.value);
    if (!task.title) return input.focus();
    const button = event.target.querySelector('button');
    button.disabled = true;
    try {
        state.tasks.unshift(await api('/tasks', 'POST', task));
        input.value = '';
        previewTask();
        render();
    } catch (error) {
        fail(error);
    } finally {
        button.disabled = false;
        input.focus();
    }
}

/* ---------- Changing tasks ---------- */
const replaceTask = task => { state.tasks = state.tasks.map(t => t.id === task.id ? task : t); };

async function toggleTask(task, box) {
    box.disabled = true;
    try {
        const saved = await api(`/tasks/${task.id}/toggle`, 'PATCH');
        replaceTask(saved);
        state.landed = saved.completed ? saved.id : null;
        render();
        state.landed = null;
        toast(saved.completed ? 'Task finished' : 'Task reopened');
    } catch (error) {
        box.disabled = false;
        fail(error);
    }
}

function openEditor(task) {
    state.editing = task;
    const form = $('edit-form');
    form.title.value = task.title;
    form.description.value = task.description || '';
    form.dueDate.value = task.dueDate || '';
    form.priority.value = task.priority || 'MEDIUM';
    $('edit-error').hidden = true;
    $('editor').showModal();
}

async function saveTask(event) {
    event.preventDefault();
    const form = event.target;
    try {
        replaceTask(await api(`/tasks/${state.editing.id}`, 'PUT', {
            title: form.title.value.trim(),
            description: form.description.value.trim() || null,
            dueDate: form.dueDate.value || null,
            priority: form.priority.value
        }));
        $('editor').close();
        render();
        toast('Changes saved');
    } catch (error) {
        $('edit-error').textContent = error.message;
        $('edit-error').hidden = false;
    }
}

/* Deleting waits for the Undo message to go away before calling the API. */
let pendingDelete = null;

function deleteTask() {
    flushDelete();
    const task = state.editing;
    const index = state.tasks.indexOf(task);
    state.tasks = state.tasks.filter(t => t !== task);
    $('editor').close();
    render();
    pendingDelete = { task, index };
    toast('Task deleted', () => {
        state.tasks.splice(index, 0, task);
        pendingDelete = null;
        render();
    });
}

function flushDelete() {
    if (!pendingDelete) return;
    const { task, index } = pendingDelete;
    pendingDelete = null;
    api(`/tasks/${task.id}`, 'DELETE', undefined, { keepalive: true }).catch(error => {
        if (state.token) { state.tasks.splice(index, 0, task); render(); }
        fail(error);
    });
}

let toastTimer;
function toast(message, undo) {
    if (!undo) flushDelete();
    const [text, button] = $('toast').children;
    text.textContent = message;
    button.hidden = !undo;
    button.onclick = () => { clearTimeout(toastTimer); $('toast').hidden = true; undo(); };
    $('toast').hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { $('toast').hidden = true; flushDelete(); }, undo ? 6000 : 3000);
}
const fail = error => toast(error.message);

/* ---------- Timeline: one square per task ---------- */
function drawTimeline(box, tasks, onPick) {
    const now = today();
    const days = [];
    for (let n = -DAYS_BACK; n <= DAYS_AHEAD; n++) {
        const day = addDays(now, n);
        const done = tasks.filter(t => finishedOn(t) === day);
        const open = tasks.filter(t => !t.completed && t.dueDate === day);
        const squares = [...done, ...open].slice(0, MAX_SQUARES)
            .map(t => el('i', { class: `${t.completed ? 'done' : isLate(t) ? 'late' : ''}${t.id === state.landed ? ' new' : ''}` }));
        const extra = done.length + open.length - squares.length;
        const date = toDate(day);
        const counts = [done.length && `${done.length} finished`, open.length && `${open.length} ${n < 0 ? 'overdue' : 'due'}`].filter(Boolean).join(', ') || 'no tasks';
        const classes = `day${n === 0 ? ' today' : ''}${n < -6 || n > 6 ? ' wide' : ''}`;
        const content = [
            extra > 0 && el('span', { class: 'more' }, `+${extra}`),
            ...squares.reverse(),
            el('span', { class: 'date' }, el('b', {}, date.toLocaleDateString(undefined, { weekday: 'narrow' })), String(date.getDate()))
        ];
        days.push(onPick
            ? el('button', { type: 'button', class: classes, 'aria-pressed': String(state.day === day), 'aria-label': `${dayName(day)}: ${counts}`, title: `${dayName(day)}: ${counts}`, onclick: () => onPick(day) }, ...content)
            : el('div', { class: classes }, ...content));
    }
    box.replaceChildren(...days);
}

function drawHeadline() {
    const now = today();
    const count = (from, to) => state.tasks.filter(t => { const d = finishedOn(t); return d && d >= from && d <= to; }).length;
    const recent = count(addDays(now, -6), now), before = count(addDays(now, -13), addDays(now, -7));
    const open = state.tasks.filter(t => !t.completed);
    const late = open.filter(isLate).length, due = open.filter(t => t.dueDate === now).length;
    const plural = n => `${n} ${n === 1 ? 'task' : 'tasks'}`;

    $('headline').textContent = recent ? `You finished ${plural(recent)} in the last 7 days`
        : open.length ? `You have ${plural(open.length)} to do` : 'Nothing left to do';

    const parts = [];
    if (recent && before) parts.push(recent === before ? 'Same as the week before.' : `${Math.abs(recent - before)} ${recent > before ? 'more' : 'fewer'} than the week before.`);
    if (due) parts.push(`${due} due today.`);
    if (late) parts.push(`${late} overdue.`);
    if (!due && !late && open.length) parts.push('Nothing is due today.');
    $('subline').textContent = parts.join(' ');
}

/* ---------- List ---------- */
function taskRow(task) {
    const box = el('button', { type: 'button', class: 'check', role: 'checkbox', 'aria-checked': String(task.completed), 'aria-label': `Finished: ${task.title}`, onclick: () => toggleTask(task, box) }, el('span'));
    box.firstChild.innerHTML = '<svg viewBox="0 0 12 12" aria-hidden="true"><path d="M2 6.5 4.8 9 10 3"/></svg>';
    const meta = el('div', { class: 'meta' });
    if (!task.completed && task.priority === 'HIGH') meta.append(el('span', { class: 'high' }, 'High priority'));
    if (!task.completed && task.priority === 'LOW') meta.append(el('span', {}, 'Low priority'));
    if (task.completed) { const d = finishedOn(task); if (d) meta.append(el('span', {}, `Finished ${dayName(d).replace(/^(Today|Yesterday)$/, w => w.toLowerCase())}`)); }
    else if (task.dueDate) meta.append(el('span', { class: isLate(task) ? 'late' : '' }, dayName(task.dueDate)));
    return el('li', { class: `task${task.completed ? ' finished' : ''}` }, box,
        el('button', { type: 'button', class: 'body', 'aria-label': `Edit ${task.title}`, onclick: () => openEditor(task) },
            el('strong', {}, task.title), task.description && el('span', {}, task.description)),
        meta);
}

function drawList() {
    const now = today(), week = addDays(now, 7), query = state.query.toLowerCase();
    const shown = state.tasks.filter(t =>
        (!query || `${t.title} ${t.description || ''}`.toLowerCase().includes(query)) &&
        (!state.day || finishedOn(t) === state.day || (!t.completed && t.dueDate === state.day)));
    const rank = { HIGH: 0, MEDIUM: 1, LOW: 2 };
    const open = shown.filter(t => !t.completed).sort((a, b) =>
        (a.dueDate || '9999').localeCompare(b.dueDate || '9999') || (rank[a.priority] ?? 1) - (rank[b.priority] ?? 1) || b.id - a.id);
    const finished = shown.filter(t => t.completed).sort((a, b) => (b.completedAt || '').localeCompare(a.completedAt || '') || b.id - a.id);
    const groups = [
        ['Overdue', open.filter(isLate), 'late'],
        ['Today', open.filter(t => t.dueDate === now)],
        ['Next 7 days', open.filter(t => t.dueDate > now && t.dueDate <= week)],
        ['Later', open.filter(t => t.dueDate > week)],
        ['No due date', open.filter(t => !t.dueDate)],
        ['Finished', finished]
    ].filter(([, tasks]) => tasks.length);

    $('filter').hidden = !state.day;
    if (state.day) $('filter').firstElementChild.textContent = `Showing ${dayName(state.day).replace(/^(Today|Tomorrow|Yesterday)$/, w => w.toLowerCase())} only.`;

    if (!groups.length) {
        const [title, text] = query ? ['No matching tasks', 'Try a different word.']
            : state.day ? ['Nothing on this day', 'Pick another day, or show all tasks.']
            : ['Add your first task', 'End with a day to set a due date, and add !high or !low to set a priority.'];
        return $('list').replaceChildren(el('div', { class: 'empty' }, el('h2', {}, title), el('p', {}, text)));
    }
    $('list').replaceChildren(...groups.map(([name, tasks, extra]) => {
        const cut = name === 'Finished' && !state.allFinished && !state.day && !query && tasks.length > FINISHED_SHOWN;
        return el('section', { class: `group ${extra || ''}` },
            el('header', {}, el('h2', {}, name), el('span', {}, String(tasks.length))),
            el('ul', {}, ...(cut ? tasks.slice(0, FINISHED_SHOWN) : tasks).map(taskRow)),
            cut && el('button', { type: 'button', class: 'link show-more', onclick: () => { state.allFinished = true; drawList(); } }, `Show all ${tasks.length} finished tasks`));
    }));
}

function pickDay(day) {
    state.day = state.day === day ? null : day;
    render();
    if (day) document.querySelector('#timeline [aria-pressed="true"]')?.focus();
}

function render() {
    drawHeadline();
    drawTimeline($('timeline'), state.tasks, pickDay);
    drawList();
}

function drawExample() {
    const finished = [1, 3, 2, 0, 4, 2, 1, 3, 5, 2, 0, 3, 4, 2, 2], due = { 0: 2, 1: 3, 2: 1, 4: 2, 5: 1, 7: 2, 11: 1 };
    const tasks = [];
    finished.forEach((n, i) => { for (let j = 0; j < n; j++) tasks.push({ completed: true, completedAt: toDate(addDays(today(), i - DAYS_BACK)).toISOString() }); });
    for (const [n, count] of Object.entries(due)) for (let j = 0; j < count; j++) tasks.push({ completed: false, dueDate: addDays(today(), Number(n)) });
    drawTimeline($('example'), tasks, null);
}

/* ---------- Start ---------- */
$('auth-form').addEventListener('submit', submitAuth);
$('auth-switch').addEventListener('click', () => setAuthMode(!signingUp));
$('logout').addEventListener('click', signOut);
$('composer').addEventListener('submit', addTask);
$('new-task').addEventListener('input', previewTask);
$('search').addEventListener('input', event => { state.query = event.target.value.trim(); drawList(); });
$('clear-filter').addEventListener('click', () => { state.day = null; render(); });
$('edit-form').addEventListener('submit', saveTask);
$('delete').addEventListener('click', deleteTask);
$('cancel').addEventListener('click', () => $('editor').close());
addEventListener('pagehide', flushDelete);

drawExample();
if (state.token) showApp(); else $('auth').hidden = false;
