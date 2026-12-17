"use strict";

const sports = {
  run: { title: "户外跑步", start: "开始跑步", route: true, metersPerSecond: 2.7 },
  walk: { title: "健走", start: "开始健走", route: true, metersPerSecond: 1.4 },
  cycle: { title: "户外骑行", start: "开始骑行", route: true, metersPerSecond: 4.6 },
  badminton: { title: "羽毛球", start: "开始羽毛球", route: false },
  stretch: { title: "拉伸", start: "开始拉伸", route: false },
};
const categories = { sport: "运动", meal: "饮食", sleep: "睡眠" };
const storageKey = "lets-go-go-go-v0";
const scenario = new URLSearchParams(location.search).get("scenario");
const screen = document.querySelector("#screen");
const bar = document.querySelector("#bar");
const nav = document.querySelector("#nav");
const sheet = document.querySelector("#sheet");
const toastElement = document.querySelector("#message");
const home = { name: "home" };
const todayPlan = { name: "plan" };
const topScreens = new Set(["home", "plan", "history"]);
let view = home;
let weekOffset = 0;
let selectedDay = "";
let countdownEndsAt = 0;
let lastWrittenSecond = -1;
let toastTimeout;
let confirmAction;
let confirmCancel;
let displayedSecond = -1;
let storageUnavailable = false;

function localDate(date = new Date()) {
  return [date.getFullYear(), two(date.getMonth() + 1), two(date.getDate())].join("-");
}

function two(number) {
  return String(number).padStart(2, "0");
}

function addDays(date, days) {
  const next = new Date(date);
  next.setDate(next.getDate() + days);
  return next;
}

function monday(offset = 0) {
  const now = new Date();
  return addDays(now, offset * 7 - (now.getDay() + 6) % 7);
}

function monthDay(date) {
  return `${date.getMonth() + 1}月${date.getDate()}日`;
}

function elapsedTime(ms) {
  const seconds = Math.floor(Math.max(0, ms) / 1000);
  const minutes = Math.floor(seconds / 60);
  if (minutes >= 60) return `${two(Math.floor(minutes / 60))}:${two(minutes % 60)}:${two(seconds % 60)}`;
  return `${two(minutes)}:${two(seconds % 60)}`;
}

function duration(ms) {
  const seconds = Math.floor(ms / 1000);
  if (!seconds && ms > 0) return "少于 1 秒";
  if (seconds < 60) return `${seconds} 秒`;
  const minutes = Math.floor(seconds / 60);
  return seconds % 60 ? `${minutes} 分 ${seconds % 60} 秒` : `${minutes} 分钟`;
}

function clockTime(date) {
  return `${two(date.getHours())}:${two(date.getMinutes())}`;
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, character =>
    ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[character]);
}

function sampleRecord(id, sport, date, minutes, meters = 0) {
  return {
    id, sport, date: localDate(date), startedAt: date.getTime(), planId: null,
    activeMs: minutes * 60000, pauseMs: 0, sample: true, route: meters > 0,
    sampleMeters: meters,
  };
}

function startingData() {
  const recent = new Date(Date.now() - 50 * 60000);
  const saturday = addDays(monday(-1), 5);
  saturday.setHours(15, 20, 0, 0);
  const lastTuesday = addDays(saturday, -4);
  lastTuesday.setHours(17, 45, 0, 0);
  return {
    nextId: 1, items: [], draft: null,
    records: [
      sampleRecord("sample-1", "run", recent, 16, 2400),
      sampleRecord("sample-2", "cycle", saturday, 31, 6900),
      sampleRecord("sample-3", "badminton", lastTuesday, 36),
    ],
  };
}

function loadData() {
  try {
    const saved = JSON.parse(localStorage.getItem(storageKey));
    if (saved && Array.isArray(saved.records) && Array.isArray(saved.items)) return saved;
  } catch {
    storageUnavailable = true;
  }
  return startingData();
}

const data = loadData();
if (data.draft && data.draft.phase !== "review") {
  data.draft.phase = "review";
  data.draft.interrupted = true;
  data.draft.activeMs = data.draft.checkpointMs || 0;
  data.draft.pauseMs = data.draft.checkpointPauseMs || 0;
  view = { name: "draft" };
}

function persist() {
  try {
    localStorage.setItem(storageKey, JSON.stringify(data));
  } catch {
    if (!storageUnavailable) announce("浏览器存储不可用，此次试用的数据会留在当前页面");
    storageUnavailable = true;
  }
}

function announce(message) {
  toastElement.textContent = message;
  clearTimeout(toastTimeout);
  toastTimeout = setTimeout(() => { toastElement.textContent = ""; }, 2800);
}

function icon(name) {
  return `<canvas class="icon" width="64" height="64" data-icon="${name}" aria-hidden="true"></canvas>`;
}

function symbol(name) {
  return `<span class="symbol ${name}">${icon(name)}</span>`;
}

function button(label, action, style = "", attributes = "") {
  return `<button type="button" class="button ${style}" data-action="${action}" ${attributes}>${label}</button>`;
}

function status(text, warning = false, location = false) {
  return `<span class="status${warning ? " warning" : ""}">${location ? '<span class="location-icon" aria-hidden="true"></span>' : ""}${text}</span>`;
}

function go(next) {
  view = next;
  displayedSecond = -1;
  render();
  if (!topScreens.has(view.name)) registerBrowserBack();
  window.scrollTo(0, 0);
  const heading = document.querySelector("h1");
  heading?.focus({ preventScroll: true });
}

function openHistory() {
  weekOffset = 0;
  selectedDay = "";
  go({ name: "history" });
}

function planItems() {
  return data.items.filter(item => item.date === localDate())
    .sort((left, right) => left.time.localeCompare(right.time) || left.id - right.id);
}

function completed(item) {
  return item.category === "sport" ? data.records.some(record => record.planId === item.id) : item.checked;
}

function itemName(item) {
  return item.category === "sport" ? sports[item.sport].title : item.title;
}

function getItem(element) {
  return data.items.find(item => item.id === Number(element.dataset.id));
}

function sortedRecords(records = data.records) {
  return [...records].sort((left, right) => right.startedAt - left.startedAt);
}

function recordRow(record) {
  const date = new Date(record.startedAt);
  return `<button type="button" class="record" data-action="open-record" data-id="${record.id}">
    ${symbol(record.sport)}<span class="grow"><strong>${sports[record.sport].title}</strong>
    <small>${monthDay(date)} · ${clockTime(date)}${record.sample ? " · 示例记录" : ""}</small></span>
    <span class="record-time">${duration(record.activeMs)}</span><span class="chevron" aria-hidden="true">›</span>
  </button>`;
}

function renderHome() {
  const items = planItems();
  const done = items.filter(completed).length;
  const latest = sortedRecords()[0];
  return `<div class="heading-row"><h1 tabindex="-1">运动</h1><small>${monthDay(new Date())}</small></div>
    <button type="button" class="card today-entry" data-action="plan">
      ${symbol("calendar")}
      <span class="grow"><strong>今日计划</strong><small>${items.length ? `已完成 ${done} / ${items.length} 项` : "今天还没有计划"} </small></span>
      <span class="chevron" aria-hidden="true">›</span>
    </button>
    ${data.draft ? `<button type="button" class="card today-entry" data-action="resume-draft">
      ${symbol(data.draft.sport)}<span class="grow"><strong>${data.draft.phase === "review" ? "待保存的运动" : "进行中的运动"}</strong>
      <small>${sports[data.draft.sport].title}${data.draft.interrupted ? " · 上次运动中断" : ""}</small></span>
      <span class="chevron" aria-hidden="true">›</span></button>` : ""}
    <section class="card sport-card" aria-labelledby="sports-heading">
      <h2 class="section-head" id="sports-heading">选择运动</h2>
      <div class="sport-grid">${Object.entries(sports).map(([key, sport]) => `
        <button type="button" class="sport-tile" data-action="prepare" data-sport="${key}">
          ${symbol(key)}<span>${sport.title}</span></button>`).join("")}</div>
    </section>
    <section class="card records-card" aria-labelledby="recent-heading">
      <div class="section-head"><h2 id="recent-heading">最近记录</h2>${button("查看全部", "history", "quiet compact")}</div>
      ${latest ? recordRow(latest) : '<p class="empty">还没有运动记录</p>'}
    </section>`;
}

function planRow(item) {
  const name = escapeHtml(itemName(item));
  const done = completed(item);
  const pendingWorkout = data.draft?.planId === item.id;
  const attributes = `data-id="${item.id}"`;
  const edit = button("编辑", "edit-item", "quiet", `${attributes} aria-label="编辑 ${name} ${item.time}"`);
  const mainAction = item.category === "sport"
    ? done ? "" : button("开始", "prepare", "primary", `${attributes} data-sport="${item.sport}" aria-label="开始 ${name} ${item.time}"`)
    : `<label class="check"><input type="checkbox" data-check-item="${item.id}" ${done ? "checked" : ""} aria-label="${name}完成状态">完成</label>`;
  return `<div class="plan-item"><time class="plan-time" datetime="${item.time}">${item.time}</time>
    ${symbol(item.category === "sport" ? item.sport : item.category)}
    <span class="grow"><strong>${name}</strong>
    <small class="${done ? "completed" : ""}">${categories[item.category]} · ${pendingWorkout ? "运动待处理" : done ? "已完成" : "待完成"}</small></span>
    <span class="item-actions">${pendingWorkout ? button("回到运动", "resume-draft", "primary") : edit + mainAction}</span></div>`;
}

function renderPlan() {
  const items = planItems();
  const done = items.filter(completed).length;
  return `<div class="heading-row"><h1 tabindex="-1">今日计划</h1><small>${monthDay(new Date())}</small></div>
    <section class="card plan-overview" aria-label="计划进度">
      <div><small>今日已完成</small><p class="plan-count"><b>${done}</b> / ${items.length} 项</p></div>
      ${button("＋ 添加事项", "add-item", "primary")}
      <progress value="${done}" max="${items.length || 1}" aria-label="今日计划完成进度"></progress>
    </section>
    <section class="card schedule-card" aria-labelledby="schedule-heading">
      <h2 class="section-head" id="schedule-heading">当天安排</h2>
      ${items.length ? `<div class="plan-timeline">${items.map(planRow).join("")}</div>` : `<div class="empty">${symbol("calendar")}<p>今天还没有计划</p></div>`}
    </section>`;
}

function renderHistory() {
  const first = monday(weekOffset);
  const days = Array.from({ length: 7 }, (_, index) => addDays(first, index));
  const dayKeys = days.map(localDate);
  const weekRecords = sortedRecords(data.records.filter(item => dayKeys.includes(item.date)));
  const dateFilter = dayKeys.includes(selectedDay) ? selectedDay : "";
  const visible = dateFilter ? weekRecords.filter(item => item.date === dateFilter) : weekRecords;
  const total = weekRecords.reduce((sum, record) => sum + record.activeMs, 0);
  const weekdays = ["一", "二", "三", "四", "五", "六", "日"];
  const calendar = days.map((date, index) => {
    const day = localDate(date);
    const minutes = weekRecords.filter(record => record.date === day).reduce((sum, record) => sum + record.activeMs, 0) / 60000;
    return `<button type="button" class="day" data-action="filter-day" data-day="${day}" aria-pressed="${selectedDay === day}"
        aria-label="周${weekdays[index]} ${monthDay(date)}，${minutes > 0 && minutes < 1 ? "不足 1" : Math.floor(minutes)} 分钟">
      <span>周${weekdays[index]}</span><b>${date.getDate()}</b><small>${minutes > 0 && minutes < 1 ? "&lt;1" : Math.floor(minutes)} 分</small>
    </button>`;
  }).join("");
  const title = dateFilter ? `${monthDay(days[dayKeys.indexOf(dateFilter)])}记录` : "整周记录";
  return `<h1 tabindex="-1">运动记录</h1><section class="card week-card" aria-label="周概览">
    <div class="week-header">${button("‹ 上一周", "prev-week", "quiet compact")}<small>${monthDay(first)} – ${monthDay(days[6])}</small>
      ${button("下一周 ›", "next-week", "quiet compact", weekOffset === 0 ? "disabled" : "")}</div>
    <div class="week-total"><div><small>该周运动时长</small><b>${duration(total)}</b></div>
      <div><small>运动次数</small><b>${weekRecords.length} 次</b></div></div>
    <div class="days">${calendar}</div></section>
    <section class="card records-card"><div class="section-head"><h2>${title}</h2>
      ${dateFilter ? button("整周", "clear-day", "secondary compact") : ""}</div>
      ${visible.length ? visible.map(recordRow).join("") :
        `<p class="empty">${dateFilter ? "当天暂无运动记录" : "这一周暂无运动记录"}</p>`}</section>`;
}

function prepReady(prep = view) {
  return !prep.blocked && scenario !== "searching" && Date.now() - prep.openedAt >= 8000;
}

function mapPanel(content = "示意地图", large = false) {
  return `<div class="map-card${large ? " tall" : ""}">
    <canvas data-map role="img" aria-label="模拟校园地图与运动轨迹"></canvas>
    <span class="map-caption">${content}</span></div>`;
}

function renderPrepare() {
  const sport = sports[view.sport];
  if (!sport.route) {
    return `<h1 tabindex="-1">${sport.title}</h1>
      <div class="card timer-card timer-prepare">${symbol(view.sport)}<div class="timer-value">00:00</div><small>运动时长</small></div>
      <div class="sticky-actions">${button(sport.start, "start-countdown", "primary block")}</div>`;
  }
  const ready = prepReady();
  return `<h1 tabindex="-1">${sport.title}</h1>
    <div class="prepare-map">
      ${mapPanel("示意地图 · 模拟定位", true)}
      <div data-prep-status>${status(view.blocked ? "定位权限未开启" : ready ? "定位就绪" : "正在定位", !ready, true)}</div>
    </div>
    <div class="sticky-actions" data-prep-actions>${prepareButtons(ready)}</div>`;
}

function prepareButtons(ready) {
  if (view.blocked) return `<div class="actions">${button("开启定位", "enable-location", "secondary")}
    ${button("仅计时开始", "start-countdown", "primary", 'data-timing-only="true"')}</div>`;
  return `${ready ? "" : '<p class="prep-hint"><small>定位就绪后开始记录轨迹</small></p>'}
    ${button(ready ? sports[view.sport].start : "先计时", "start-countdown", "primary block")}`;
}

function renderCountdown() {
  return `<div class="countdown"><h1 tabindex="-1">${sports[view.prep.sport].title}</h1>
    <strong data-countdown>3</strong>${button("取消", "back", "secondary")}</div>`;
}

function activeDuration(draft, now = Date.now()) {
  return draft.activeMs + (draft.phase === "running" ? Math.max(0, now - draft.resumedAt) : 0);
}

function pauseDuration(draft, now = Date.now()) {
  return draft.pauseMs + (draft.phase === "paused" ? Math.max(0, now - draft.pausedAt) : 0);
}

function routeMetrics(record, activeMs) {
  if (!record.route) return { meters: 0, validSeconds: 0, gap: 0 };
  const seconds = activeMs / 1000;
  if (record.sample) return { meters: record.sampleMeters, validSeconds: seconds, gap: 0 };
  const firstFix = record.firstFix;
  const initialGap = Math.min(seconds, firstFix);
  const laterGap = Math.max(0, Math.min(seconds, 13) - 8);
  const validSeconds = Math.max(0, seconds - initialGap - laterGap);
  return {
    meters: sports[record.sport].metersPerSecond * validSeconds,
    validSeconds, gap: initialGap + laterGap,
  };
}

function routeStats(record, time) {
  const metrics = routeMetrics(record, time);
  const { meters, validSeconds } = metrics;
  const distance = meters < 1000 ? Math.floor(meters) : (meters / 1000).toFixed(2);
  const distanceUnit = meters < 1000 ? "米" : "公里";
  const hasDistance = meters > 0 && validSeconds > 0;
  const cycling = record.sport === "cycle";
  const speed = !hasDistance ? "—" :
    cycling ? (meters / validSeconds * 3.6).toFixed(1) : elapsedTime(validSeconds * 1000000 / meters);
  const speedUnit = cycling ? "km/h" : "分/公里";
  return `<div class="metrics"><div><strong>${distance} <span>${distanceUnit}</span></strong><small>已记录里程</small></div>
    <div><strong>${speed} <span>${hasDistance ? speedUnit : ""}</span></strong><small>${cycling ? "平均速度" : "平均配速"}</small></div></div>`;
}

function liveSignal(draft, time) {
  if (draft.phase === "paused") return status("已暂停", true);
  if (!draft.route) return status("运动中");
  const seconds = time / 1000;
  if (seconds < draft.firstFix) return status("正在定位 · 计时中", true, true);
  if (seconds >= 8 && seconds < 13) return status("定位中断 · 计时继续", true, true);
  return status("运动中 · 定位就绪", false, true);
}

function renderWorkout() {
  const draft = data.draft;
  const time = activeDuration(draft);
  return `<h1 tabindex="-1">${sports[draft.sport].title}</h1>
    <section class="card timer-card timer-live" aria-label="运动计时">
      <div data-live-status>${liveSignal(draft, time)}</div>
      <div class="timer-value" data-timer>${elapsedTime(time)}</div><small>运动时长</small>
      ${draft.route ? `<div data-live-stats>${routeStats(draft, time)}</div>` : ""}
    </section>
    ${draft.route ? button("查看轨迹", "show-map", "secondary") : ""}
    <div class="sticky-actions"><div class="actions">
      ${button(draft.phase === "paused" ? "▶ 继续" : "Ⅱ 暂停", "toggle-pause", "primary")}
      ${button("结束", "end-workout", "secondary")}</div></div>`;
}

function renderDetails(record, saved) {
  const date = new Date(record.startedAt);
  const tracked = routeMetrics(record, record.activeMs);
  const hasRoute = record.route && tracked.meters > 0;
  const linked = record.planId && data.items.some(item => item.id === record.planId);
  return `<div><h1 tabindex="-1">${sports[record.sport].title}</h1>
      <small>${monthDay(date)} · ${clockTime(date)} 开始${record.sample ? " · 示例记录" : ""}</small></div>
    <section class="card timer-card">
      ${saved ? status(linked ? "已保存 · 计划已完成" : "已保存") : record.interrupted ? status("上次运动中断", true) : ""}
      <div class="timer-value">${elapsedTime(record.activeMs)}</div><small>运动时长</small>
      ${record.pauseMs ? `<small>累计暂停 ${duration(record.pauseMs)}</small>` : ""}
      ${hasRoute ? routeStats(record, record.activeMs) : sports[record.sport].route ? '<small>本次仅记录时长</small>' : ""}
    </section>
    ${hasRoute ? `<button type="button" class="map-card map-trigger" data-action="show-map" aria-label="放大轨迹">
      <canvas data-map role="img" aria-label="本次运动的模拟静态轨迹"></canvas><span class="map-caption">放大轨迹 ›</span></button>
      ${tracked.gap ? button(`<span class="location-icon" aria-hidden="true"></span>定位中断 · ${duration(tracked.gap * 1000)}`, "show-gap", "secondary") : ""}` : ""}
    <div class="sticky-actions">${saved ?
      `${button("查看本周记录", "history", "primary block")}
        <div class="spread detail-secondary">${linked ? button("返回今日计划", "plan", "quiet") : ""}
        ${button("删除运动记录", "delete-record", "danger")}</div>` :
      `<div class="actions">${button("保存", "save", "primary", record.activeMs <= 0 ? "disabled" : "")}
        ${button("放弃本次", "discard", "secondary")}</div>`}</div>`;
}

function currentRecord() {
  if (view.name === "record") return data.records.find(item => item.id === view.id);
  if (["workout", "draft"].includes(view.name)) return data.draft;
  return null;
}

function render() {
  const mainViews = { home: ["运动", "run"], plan: ["计划", "calendar"], history: ["记录", "history"] };
  const navigable = topScreens.has(view.name);
  bar.innerHTML = navigable ? '<span class="brand"><span class="brand-mark" aria-hidden="true"></span>Let’s Go Go Go</span>' :
    button("‹", "back", "bar-back", 'aria-label="返回"');
  nav.innerHTML = navigable ? Object.entries(mainViews).map(([item, [title, glyph]]) =>
    button(`<span class="nav-icon">${icon(glyph)}</span><span>${title}</span>`, item, "nav-tab",
      view.name === item ? 'aria-current="page"' : "")).join("") : "";
  screen.dataset.view = view.name;
  switch (view.name) {
    case "home": screen.innerHTML = renderHome(); break;
    case "plan": screen.innerHTML = renderPlan(); break;
    case "history": screen.innerHTML = renderHistory(); break;
    case "prep": screen.innerHTML = renderPrepare(); break;
    case "countdown": screen.innerHTML = renderCountdown(); break;
    case "workout": screen.innerHTML = renderWorkout(); break;
    case "draft": screen.innerHTML = renderDetails(data.draft, false); break;
    case "record": screen.innerHTML = renderDetails(currentRecord(), true); break;
  }
  drawIcons();
  drawMaps();
}

function drawIcons() {
  for (const canvas of document.querySelectorAll("[data-icon]")) {
    const context = canvas.getContext("2d");
    if (!context) continue;
    context.clearRect(0, 0, canvas.width, canvas.height);
    context.save();
    context.scale(canvas.width / 26, canvas.height / 26);
    context.strokeStyle = getComputedStyle(canvas).color;
    context.lineWidth = 1.8;
    context.lineJoin = "round";
    context.lineCap = "round";
    const line = (...points) => {
      context.beginPath();
      points.forEach(([x, y], index) => index ? context.lineTo(x, y) : context.moveTo(x, y));
      context.stroke();
    };
    const circle = (x, y, radius) => {
      context.beginPath();
      context.arc(x, y, radius, 0, Math.PI * 2);
      context.stroke();
    };
    switch (canvas.dataset.icon) {
      case "run":
        circle(17.5, 4.6, 2.2);
        line([5, 11], [10, 7.5], [15.6, 9], [19, 12], [23, 10.5]);
        line([15.6, 9], [12, 15], [17, 17.5], [14.5, 23]);
        line([12, 15], [8, 19], [3.5, 21.5]);
        break;
      case "walk":
        circle(13.5, 4.5, 2.3);
        line([8, 14], [10, 9.5], [14, 9], [16.5, 13], [20.5, 14]);
        line([14, 9], [13, 16], [17.5, 20], [18.5, 24]);
        line([13, 16], [11, 21], [8, 24]);
        break;
      case "cycle":
        circle(6, 18.5, 4.4);
        circle(20.5, 18.5, 4.4);
        circle(16, 4.8, 2.1);
        line([6, 18.5], [11.5, 13], [15, 18.5], [6, 18.5]);
        line([15, 18.5], [12, 10.5], [14, 8], [17, 11], [20, 11], [20.5, 18.5]);
        break;
      case "badminton":
        context.beginPath();
        context.ellipse(16.6, 8.4, 4.3, 6.4, Math.PI / 5, 0, Math.PI * 2);
        context.stroke();
        line([14, 14], [7, 23]);
        line([6, 8], [8.5, 6], [9, 3.5], [5, 4], [4, 6], [6, 8]);
        break;
      case "stretch":
        circle(13, 5, 2.1);
        line([4, 11], [9, 11], [13, 9], [17, 11], [22, 11]);
        line([13, 9], [13, 16], [7, 20], [4, 20]);
        line([13, 16], [19, 20], [22, 20]);
        break;
      case "calendar":
        context.beginPath();
        context.roundRect(4, 6, 18, 16, 3);
        context.stroke();
        line([4, 11], [22, 11]);
        line([9, 4], [9, 8]);
        line([17, 4], [17, 8]);
        line([9, 16], [12, 19], [17, 14]);
        break;
      case "history":
        context.beginPath();
        context.roundRect(4, 4, 18, 18, 4);
        context.stroke();
        line([9, 17], [9, 13]);
        line([13, 17], [13, 9]);
        line([17, 17], [17, 11]);
        break;
      case "meal":
        line([5, 4], [5, 10], [7, 12], [10, 12], [12, 10], [12, 4]);
        line([8.5, 4], [8.5, 22]);
        line([20, 22], [20, 4], [17, 7], [16, 12], [20, 12]);
        break;
      case "sleep":
        context.beginPath();
        context.moveTo(14, 4);
        context.bezierCurveTo(3, 3, 2, 21, 13, 22);
        context.bezierCurveTo(18, 23, 22, 19, 22, 14);
        context.bezierCurveTo(16, 19, 8, 12, 14, 4);
        context.stroke();
        line([20, 4], [20, 10]);
        line([17, 7], [23, 7]);
        break;
    }
    context.restore();
  }
}

const course = [
  [0, 14, 74], [3, 22, 61], [6, 32, 59], [8, 40, 45], [13, 52, 35],
  [16, 63, 39], [18, 72, 32], [22, 83, 37], [26, 88, 50],
];

function coursePoint(time) {
  const nextIndex = course.findIndex(point => point[0] >= time);
  if (nextIndex <= 0) return course[nextIndex === 0 ? 0 : course.length - 1].slice(1);
  const [since, x1, y1] = course[nextIndex - 1];
  const [until, x2, y2] = course[nextIndex];
  const part = (time - since) / (until - since);
  return [x1 + (x2 - x1) * part, y1 + (y2 - y1) * part];
}

function drawCampus(canvas, record, elapsedMs) {
  const context = canvas.getContext("2d");
  const { width, height } = canvas.getBoundingClientRect();
  if (!context || width < 1 || height < 1) return;
  const pixelRatio = window.devicePixelRatio || 1;
  canvas.width = Math.round(width * pixelRatio);
  canvas.height = Math.round(height * pixelRatio);
  context.setTransform(canvas.width / 100, 0, 0, canvas.height / 100, 0, 0);
  context.fillStyle = "#e9eee6";
  context.fillRect(0, 0, 100, 100);
  const block = (x, y, w, h, color) => {
    context.fillStyle = color;
    context.beginPath();
    context.roundRect(x, y, w, h, 2);
    context.fill();
  };
  block(5, 9, 31, 36, "#cbdcc6");
  block(58, 9, 32, 19, "#dbe0d2");
  block(57, 62, 35, 27, "#d3dec9");
  block(26, 73, 21, 14, "#e6dbcb");
  block(62, 67, 25, 16, "#e5d8c8");
  context.strokeStyle = "#faf8ef";
  context.lineWidth = 5;
  context.lineJoin = "round";
  context.lineCap = "round";
  context.beginPath();
  context.moveTo(2, 73); context.lineTo(29, 59); context.lineTo(48, 30); context.lineTo(97, 37);
  context.moveTo(43, 4); context.lineTo(49, 31); context.lineTo(48, 96);
  context.moveTo(7, 50); context.lineTo(35, 51); context.lineTo(70, 55); context.lineTo(98, 52);
  context.stroke();
  context.strokeStyle = "#b3c5a7";
  context.lineWidth = 1.1;
  context.beginPath();
  context.roundRect(8, 13, 25, 28, 9);
  context.stroke();
  const mapLabel = (text, x, y, color = "#496257") => {
    context.save();
    context.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
    context.font = "13px system-ui, Microsoft YaHei, sans-serif";
    context.fillStyle = color;
    const left = Math.min(width * x / 100, width - context.measureText(text).width - 8);
    context.fillText(text, left, height * y / 100);
    context.restore();
  };
  mapLabel("运动场", 12, 28);
  mapLabel("校园步道", 58, 19);
  mapLabel("体育馆", 69, 77);

  const marker = ([x, y], fill, text) => {
    context.save();
    context.setTransform(pixelRatio, 0, 0, pixelRatio, 0, 0);
    context.fillStyle = fill;
    context.beginPath();
    context.arc(width * x / 100, height * y / 100, 5.5, 0, Math.PI * 2);
    context.fill();
    context.restore();
    mapLabel(text, x - 5, y - 3, fill);
  };
  if (!record?.route) {
    if (view.name !== "prep" || prepReady()) marker([14, 74], "#2761a3", "当前位置");
    return;
  }
  const time = record.sample ? 26 : Math.min(26, elapsedMs / 1000);
  const firstFix = record.sample ? 0 : record.firstFix;
  if (time <= firstFix) return;
  const segments = record.sample ? [[0, 26]] : [
    [firstFix, Math.min(time, 8)], [13, time],
  ].filter(([from, to]) => to > from);
  context.strokeStyle = "#146d53";
  context.lineWidth = 2;
  for (const [from, to] of segments) {
    context.beginPath();
    context.moveTo(...coursePoint(from));
    course.filter(point => point[0] > from && point[0] < to).forEach(([, x, y]) => context.lineTo(x, y));
    context.lineTo(...coursePoint(to));
    context.stroke();
  }
  marker(coursePoint(firstFix), "#146d53", "起点");
  if (!record.sample && time > 8) {
    marker(coursePoint(8), "#955715", time <= 13 && view.name !== "workout" ? "终点 · 断点" : "断点");
  }
  if (time > 13 || record.sample || time <= 8) {
    marker(coursePoint(time), "#193f33", view.name === "workout" ? "当前位置" : "终点");
  }
}

function drawMaps() {
  const record = currentRecord();
  const time = record && view.name === "workout" ? activeDuration(record) : record?.activeMs || 0;
  for (const canvas of document.querySelectorAll("[data-map]")) drawCampus(canvas, record, time);
}

function openSheet(content) {
  confirmAction = undefined;
  confirmCancel = undefined;
  sheet.innerHTML = content;
  const clock = sheet.querySelector("[data-clock]");
  if (clock) updatePlanClock(clock);
  if (!sheet.open) sheet.showModal();
  else sheet.querySelector("button, input, select")?.focus();
  registerBrowserBack();
  drawMaps();
}

function closeSheet() {
  if (sheet.open) sheet.close();
  confirmAction = undefined;
  confirmCancel = undefined;
}

function confirmSheet(title, note, label, action, cancellation) {
  openSheet(`<h2 id="sheet-title">${escapeHtml(title)}</h2>${note ? `<p>${escapeHtml(note)}</p>` : ""}
    <div class="actions">${button("取消", "cancel-confirm", "secondary")}
    ${button(label, "confirm", "danger")}</div>`);
  confirmAction = action;
  confirmCancel = cancellation;
}

const planTimePattern = /^(?:[01]\d|2[0-3]):[0-5]\d$/;
let clockDrag;

function planClock(value) {
  const time = planTimePattern.test(value) ? value : clockTime(new Date());
  const marks = Array.from({ length: 12 }, (_, index) => {
    const angle = index * Math.PI / 6;
    const x = 50 + 37 * Math.sin(angle);
    const y = 50 - 37 * Math.cos(angle);
    return `<span class="clock-number" style="left:${x}%;top:${y}%"></span>`;
  }).join("");
  return `<fieldset class="plan-clock" data-clock data-clock-part="hour">
    <legend>时间</legend>
    <input type="hidden" name="time" value="${time}">
    <div class="clock-readout" role="group" aria-label="选择要调整的指针">
      <button type="button" data-clock-mode="hour"><strong data-clock-hour></strong><span>小时</span></button>
      <span class="clock-colon" aria-hidden="true">:</span>
      <button type="button" data-clock-mode="minute"><strong data-clock-minute></strong><span>分钟</span></button>
    </div>
    <div class="clock-period" role="group" aria-label="小时范围">
      <button type="button" data-clock-period="0">00–11 时</button>
      <button type="button" data-clock-period="12">12–23 时</button>
    </div>
    <div class="clock-face" data-clock-face role="slider" tabindex="0" aria-describedby="clock-hint">
      <div class="clock-numbers" aria-hidden="true">${marks}</div>
      <span class="clock-hand short" aria-hidden="true"></span>
      <span class="clock-hand long" aria-hidden="true"></span>
      <span class="clock-pin" aria-hidden="true"></span>
    </div>
    <p id="clock-hint" class="clock-hint"></p>
    <details class="clock-manual">
      <summary>键入时间</summary>
      <label>时间<input type="time" data-clock-manual value="${time}"></label>
    </details>
  </fieldset>`;
}

function updatePlanClock(clock, time = clock.querySelector('[name="time"]').value) {
  const [hour, minute] = time.split(":").map(Number);
  const part = clock.dataset.clockPart;
  const selectingHour = part === "hour";
  const half = hour < 12 ? 0 : 12;
  clock.querySelector('[name="time"]').value = time;
  clock.querySelector("[data-clock-manual]").value = time;
  clock.querySelector("[data-clock-hour]").textContent = two(hour);
  clock.querySelector("[data-clock-minute]").textContent = two(minute);
  for (const control of clock.querySelectorAll("[data-clock-mode]")) {
    control.setAttribute("aria-pressed", String(control.dataset.clockMode === part));
  }
  for (const control of clock.querySelectorAll("[data-clock-period]")) {
    control.setAttribute("aria-pressed", String(Number(control.dataset.clockPeriod) === half));
  }
  clock.querySelectorAll(".clock-number").forEach((mark, index) => {
    const value = selectingHour ? half + index : index * 5;
    mark.textContent = two(value);
    mark.classList.toggle("selected", value === (selectingHour ? hour : minute));
  });
  const face = clock.querySelector("[data-clock-face]");
  const unit = selectingHour ? "小时" : "分钟";
  const value = selectingHour ? hour : minute;
  face.style.setProperty("--short-angle", `${(hour % 12) * 30 + minute * 0.5}deg`);
  face.style.setProperty("--long-angle", `${minute * 6}deg`);
  face.setAttribute("aria-label", `选择${unit}`);
  face.setAttribute("aria-valuemin", "0");
  face.setAttribute("aria-valuemax", selectingHour ? "23" : "59");
  face.setAttribute("aria-valuenow", String(value));
  face.setAttribute("aria-valuetext", `${value} ${selectingHour ? "时" : "分"}`);
  clock.querySelector(".clock-hint").textContent = selectingHour ? "点钟面或拖动短针选小时" : "点钟面或拖动长针选分钟";
}

function setClockPart(clock, part, value) {
  const [hour, minute] = clock.querySelector('[name="time"]').value.split(":").map(Number);
  if (value === (part === "hour" ? hour : minute)) return;
  updatePlanClock(clock, part === "hour" ? `${two(value)}:${two(minute)}` : `${two(hour)}:${two(value)}`);
}

function pointClockHand(event, face) {
  const bounds = face.getBoundingClientRect();
  const x = event.clientX - bounds.left - bounds.width / 2;
  const y = event.clientY - bounds.top - bounds.height / 2;
  if (Math.hypot(x, y) < bounds.width * 0.08) return false;
  const clock = face.closest("[data-clock]");
  const part = clock.dataset.clockPart;
  const steps = part === "hour" ? 12 : 60;
  const ringValue = (Math.round(Math.atan2(x, -y) * steps / (2 * Math.PI)) + steps) % steps;
  const hourHalf = part === "hour" && Number(face.getAttribute("aria-valuenow")) >= 12 ? 12 : 0;
  setClockPart(clock, part, ringValue + hourHalf);
  return true;
}

function addItemSheet() {
  const now = clockTime(new Date());
  openSheet(`<h2 id="sheet-title">添加事项</h2><form class="form" data-form="add">
    <div class="plan-fields">
      <label>类别<select name="category">
        ${Object.entries(categories).map(([key, name]) => `<option value="${key}">${name}</option>`).join("")}</select></label>
      <label data-sport-select>运动项目<select name="sport">
        ${Object.entries(sports).map(([key, sport]) => `<option value="${key}">${sport.title}</option>`).join("")}</select></label>
      <label data-title-field hidden>事项名称<input name="title" maxlength="24" placeholder="例如晚饭"></label>
    </div>
    ${planClock(now)}
    <div class="actions">${button("取消", "close-sheet", "secondary")}<button class="button primary" type="submit">添加</button></div>
  </form>`);
}

function resumeDraft() {
  closeSheet();
  if (data.draft) go({ name: data.draft.phase === "review" ? "draft" : "workout" });
}

function editItemSheet(item) {
  if (!item) return;
  if (data.draft?.planId === item.id) {
    resumeDraft();
    return;
  }
  openSheet(`<h2 id="sheet-title">编辑 ${escapeHtml(itemName(item))}</h2>
    <form class="form" data-form="edit" data-id="${item.id}">
      ${planClock(item.time)}
      <div class="actions">${button("取消", "close-sheet", "secondary")}<button class="button primary" type="submit">保存</button></div>
      ${button("删除这项计划", "delete-item", "danger", `data-id="${item.id}"`)}
    </form>`);
}

function prepare(element) {
  const item = getItem(element);
  if (data.draft) {
    resumeDraft();
    return;
  }
  if (item && completed(item)) return;
  if (!sports[element.dataset.sport]) return;
  go({
    name: "prep", sport: element.dataset.sport, planId: item?.id || null,
    openedAt: Date.now(), blocked: scenario === "no-location",
    origin: item ? todayPlan : home,
  });
}

function beginWorkout() {
  const { prep, timingOnly } = view;
  if (data.draft) {
    resumeDraft();
    return;
  }
  const now = Date.now();
  data.draft = {
    id: `workout-${data.nextId++}`, sport: prep.sport, date: localDate(new Date(now)),
    startedAt: now, phase: "running", resumedAt: now, pausedAt: 0, activeMs: 0,
    pauseMs: 0, checkpointMs: 0, checkpointPauseMs: 0, planId: prep.planId,
    route: sports[prep.sport].route && !timingOnly, firstFix: prepReady(prep) ? 0 : 2,
  };
  lastWrittenSecond = -1;
  persist();
  go({ name: "workout" });
}

function togglePause() {
  const draft = data.draft;
  const now = Date.now();
  if (draft.phase === "running") {
    draft.activeMs = activeDuration(draft, now);
    draft.checkpointMs = draft.activeMs;
    draft.phase = "paused";
    draft.pausedAt = now;
  } else {
    draft.pauseMs = pauseDuration(draft, now);
    draft.checkpointPauseMs = draft.pauseMs;
    draft.phase = "running";
    draft.resumedAt = now;
  }
  persist();
  render();
  screen.querySelector('[data-action="toggle-pause"]')?.focus();
}

function finishWorkout() {
  const draft = data.draft;
  draft.activeMs = activeDuration(draft);
  draft.pauseMs = pauseDuration(draft);
  draft.phase = "review";
  persist();
  go({ name: "draft" });
}

function saveWorkout() {
  const draft = data.draft;
  if (draft?.phase !== "review" || draft.activeMs <= 0) return;
  data.records.push(draft);
  draft.phase = "saved";
  data.draft = null;
  persist();
  go({ name: "record", id: draft.id, origin: draft.planId ? todayPlan : home });
}

function deleteItem(item) {
  if (data.draft?.planId === item.id) {
    resumeDraft();
    return;
  }
  data.items = data.items.filter(candidate => candidate.id !== item.id);
  for (const record of data.records) {
    if (record.planId === item.id) record.planId = null;
  }
  persist();
  render();
  announce("已删除计划事项");
}

function cancelConfirmation() {
  const callback = confirmCancel;
  closeSheet();
  callback?.();
}

function back() {
  closeSheet();
  if (view.name === "countdown") {
    countdownEndsAt = 0;
    go(view.prep);
  } else if (view.name === "prep" || view.name === "record") {
    go(view.origin);
  } else {
    go(home);
  }
}

function registerBrowserBack() {
  if (!history.state?.prototypeBack) history.pushState({ prototypeBack: true }, "");
}

window.addEventListener("popstate", () => {
  if (history.state?.prototypeBack) return;
  if (sheet.open) {
    cancelConfirmation();
    if (!topScreens.has(view.name)) registerBrowserBack();
  } else if (!topScreens.has(view.name)) {
    back();
  }
});

document.addEventListener("click", event => {
  const control = event.target.closest("[data-action]");
  if (!control || control.disabled) return;
  switch (control.dataset.action) {
    case "home": go(home); break;
    case "plan": go(todayPlan); break;
    case "history": openHistory(); break;
    case "back": back(); break;
    case "open-record": go({ name: "record", id: control.dataset.id, origin: view }); break;
    case "prev-week": weekOffset--; selectedDay = ""; render(); break;
    case "next-week": weekOffset = Math.min(0, weekOffset + 1); selectedDay = ""; render(); break;
    case "filter-day": selectedDay = control.dataset.day; render(); break;
    case "clear-day": selectedDay = ""; render(); break;
    case "add-item": addItemSheet(); break;
    case "edit-item": editItemSheet(getItem(control)); break;
    case "delete-item": {
      const item = getItem(control);
      if (!item) break;
      const linked = data.records.some(record => record.planId === item.id);
      confirmSheet(`删除 ${item.time} 的${itemName(item)}计划？`,
        linked ? "运动记录仍可在历史中查看。" : "", "确认删除",
        () => deleteItem(item), () => editItemSheet(item));
      break;
    }
    case "prepare": prepare(control); break;
    case "enable-location": view.blocked = false; view.openedAt = Date.now(); render(); break;
    case "start-countdown":
      countdownEndsAt = Date.now() + 3000;
      go({ name: "countdown", prep: view, timingOnly: control.dataset.timingOnly === "true" });
      break;
    case "resume-draft": resumeDraft(); break;
    case "toggle-pause": togglePause(); break;
    case "end-workout":
      confirmSheet("结束本次运动？", "接下来可以核对运动记录。", "确认结束", finishWorkout);
      break;
    case "save": saveWorkout(); break;
    case "discard":
      confirmSheet("放弃本次运动？", "本次草稿将被移除。", "确认放弃", () => {
        const linked = data.draft?.planId;
        data.draft = null;
        persist();
        go(linked ? todayPlan : home);
      });
      break;
    case "delete-record": {
      const record = currentRecord();
      confirmSheet("删除这条运动记录？", record.planId ? "对应的计划事项会回到待完成。" : "", "确认删除", () => {
        data.records = data.records.filter(item => item.id !== record.id);
        persist();
        go(view.origin);
      });
      break;
    }
    case "show-map": {
      const record = currentRecord();
      const time = view.name === "workout" ? activeDuration(record) : record.activeMs;
      const gap = routeMetrics(record, time).gap;
      openSheet(`<h2 id="sheet-title">运动轨迹</h2>${mapPanel("示意地图 · 模拟轨迹", true)}
        ${gap ? button("查看定位断点", "show-gap", "secondary block") : ""}
        ${button("返回", "close-sheet", "quiet block")}`);
      break;
    }
    case "show-gap": {
      const record = currentRecord();
      const time = view.name === "workout" ? activeDuration(record) : record.activeMs;
      const gap = routeMetrics(record, time).gap;
      openSheet(`<h2 id="sheet-title">定位中断</h2><p>这次有 ${duration(Math.round(gap * 1000))} 没有定位。
        这段时间计入运动时长，里程与配速或速度按有定位的路段计算。</p>
        ${button("关闭", "close-sheet", "primary block")}`);
      break;
    }
    case "close-sheet": closeSheet(); break;
    case "cancel-confirm": cancelConfirmation(); break;
    case "confirm": {
      const action = confirmAction;
      closeSheet();
      action?.();
      break;
    }
  }
});

sheet.addEventListener("click", event => {
  const control = event.target.closest("[data-clock-mode], [data-clock-period]");
  if (!control) return;
  const clock = control.closest("[data-clock]");
  if (control.dataset.clockMode) {
    clock.dataset.clockPart = control.dataset.clockMode;
    updatePlanClock(clock);
    return;
  }
  const hour = Number(clock.querySelector("[data-clock-hour]").textContent);
  setClockPart(clock, "hour", hour % 12 + Number(control.dataset.clockPeriod));
});

sheet.addEventListener("pointerdown", event => {
  const face = event.target.closest("[data-clock-face]");
  if (!face || !event.isPrimary || event.button !== 0) return;
  const mark = event.target.closest(".clock-number");
  if (mark) {
    const clock = face.closest("[data-clock]");
    setClockPart(clock, clock.dataset.clockPart, Number(mark.textContent));
  } else if (!pointClockHand(event, face)) {
    return;
  }
  clockDrag = { x: event.clientX, y: event.clientY, moved: false };
  face.setPointerCapture(event.pointerId);
});

sheet.addEventListener("pointermove", event => {
  const face = event.target.closest("[data-clock-face]");
  if (!clockDrag || !face?.hasPointerCapture(event.pointerId)) return;
  if (!clockDrag.moved && Math.hypot(event.clientX - clockDrag.x, event.clientY - clockDrag.y) < 6) return;
  clockDrag.moved = true;
  pointClockHand(event, face);
});

sheet.addEventListener("pointerup", event => {
  const face = event.target.closest("[data-clock-face]");
  if (!face?.hasPointerCapture(event.pointerId)) return;
  if (clockDrag?.moved) pointClockHand(event, face);
  const clock = face.closest("[data-clock]");
  if (clock.dataset.clockPart === "hour") {
    clock.dataset.clockPart = "minute";
    updatePlanClock(clock);
  }
});

sheet.addEventListener("lostpointercapture", event => {
  if (event.target.matches("[data-clock-face]")) clockDrag = undefined;
});

sheet.addEventListener("keydown", event => {
  const face = event.target.closest("[data-clock-face]");
  if (!face) return;
  const clock = face.closest("[data-clock]");
  const part = clock.dataset.clockPart;
  if (event.key === "Enter" && part === "hour") {
    event.preventDefault();
    clock.dataset.clockPart = "minute";
    updatePlanClock(clock);
    return;
  }
  const max = Number(face.getAttribute("aria-valuemax"));
  const current = Number(face.getAttribute("aria-valuenow"));
  const steps = { ArrowDown: -1, ArrowLeft: -1, ArrowUp: 1, ArrowRight: 1 };
  const next = event.key === "Home" ? 0 : event.key === "End" ? max : current + steps[event.key];
  if (!Number.isFinite(next)) return;
  event.preventDefault();
  setClockPart(clock, part, Math.min(max, Math.max(0, next)));
});

sheet.addEventListener("input", event => {
  const field = event.target;
  if (field.matches("[data-clock-manual]") && planTimePattern.test(field.value)) {
    updatePlanClock(field.closest("[data-clock]"), field.value);
  }
});

sheet.addEventListener("focusout", event => {
  const field = event.target;
  if (field.matches("[data-clock-manual]") && !planTimePattern.test(field.value)) {
    field.value = field.closest("[data-clock]").querySelector('[name="time"]').value;
  }
});

document.addEventListener("change", event => {
  const field = event.target;
  if (field.name === "category") {
    const sport = field.value === "sport";
    sheet.querySelector("[data-sport-select]").hidden = !sport;
    sheet.querySelector("[data-title-field]").hidden = sport;
    const title = sheet.querySelector('[name="title"]');
    title.required = !sport;
    title.placeholder = field.value === "sleep" ? "例如就寝" : "例如晚饭";
  }
  if (field.dataset.checkItem) {
    const item = data.items.find(candidate => candidate.id === Number(field.dataset.checkItem));
    if (!item || item.category === "sport") return;
    item.checked = field.checked;
    persist();
    render();
    document.querySelector(`[data-check-item="${item.id}"]`)?.focus();
  }
});

sheet.addEventListener("submit", event => {
  event.preventDefault();
  const form = event.target;
  const fields = new FormData(form);
  const time = String(fields.get("time"));
  if (!planTimePattern.test(time)) return;
  if (form.dataset.form === "add") {
    const category = fields.get("category");
    const title = String(fields.get("title") || "").trim();
    if (category !== "sport" && !title) {
      const field = form.querySelector('[name="title"]');
      field.value = "";
      field.reportValidity();
      return;
    }
    data.items.push({
      id: data.nextId++, date: localDate(), category, time, checked: false,
      sport: category === "sport" ? fields.get("sport") : null, title,
    });
  } else {
    const item = getItem(form);
    if (!item) return;
    if (data.draft?.planId === item.id) {
      resumeDraft();
      return;
    }
    item.time = time;
  }
  persist();
  closeSheet();
  render();
});

sheet.addEventListener("cancel", event => {
  event.preventDefault();
  cancelConfirmation();
});

function tick() {
  const now = Date.now();
  const draft = data.draft;
  if (draft && draft.phase !== "review") {
    const second = Math.floor((now - draft.startedAt) / 1000);
    if (second !== lastWrittenSecond) {
      lastWrittenSecond = second;
      draft.checkpointMs = activeDuration(draft, now);
      draft.checkpointPauseMs = pauseDuration(draft, now);
      persist();
    }
  }

  if (view.name === "countdown") {
    const remaining = Math.ceil((countdownEndsAt - now) / 1000);
    if (remaining <= 0) beginWorkout();
    else screen.querySelector("[data-countdown]").textContent = remaining;
  } else if (view.name === "workout") {
    const time = activeDuration(draft, now);
    const second = Math.floor(time / 1000);
    if (second !== displayedSecond) {
      displayedSecond = second;
      screen.querySelector("[data-timer]").textContent = elapsedTime(time);
      screen.querySelector("[data-live-status]").innerHTML = liveSignal(draft, time);
      const stats = screen.querySelector("[data-live-stats]");
      if (stats) stats.innerHTML = routeStats(draft, time);
      drawMaps();
    }
  } else if (view.name === "prep" && sports[view.sport].route && prepReady() && !view.ready) {
    view.ready = true;
    screen.querySelector("[data-prep-status]").innerHTML = status("定位就绪", false, true);
    screen.querySelector("[data-prep-actions]").innerHTML = prepareButtons(true);
    drawMaps();
  }
}

window.addEventListener("resize", drawMaps);
persist();
render();
if (!topScreens.has(view.name)) registerBrowserBack();
setInterval(tick, 120);
